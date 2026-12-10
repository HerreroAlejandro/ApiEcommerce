package com.api.crud.services;

import com.api.crud.DTO.DigitalDeliveryResponseDTO;
import com.api.crud.DTO.DownloadTokenResponseDTO;
import com.api.crud.exceptions.*;
import com.api.crud.models.entity.*;
import com.api.crud.models.enums.*;
import com.api.crud.repositories.*;

import jakarta.annotation.PostConstruct;

import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class DigitalDeliveryService {

    private final DigitalDeliveryDao deliveries;

    private final OrderDao orders;

    private final DigitalDeliveryWorkflow workflow;

    private final ModelMapper mapper;

    private final DigitalFileGateway files;

    @Autowired
    private ApplicationEventPublisher events;

    private final SecureRandom random = new SecureRandom();

    @Value("${digital.download.token-minutes:15}")
    private long tokenMinutes = 15;

    public DigitalDeliveryService(
            DigitalDeliveryDao deliveries,
            OrderDao orders,
            DigitalDeliveryWorkflow workflow,
            ModelMapper mapper,
            DigitalFileGateway files) {
        this.deliveries = deliveries;
        this.orders = orders;
        this.workflow = workflow;
        this.mapper = mapper;
        this.files = files;
    }

    @PostConstruct
    void validateTokenMinutes() {
        if (tokenMinutes < 1)
            throw new IllegalStateException("La duracion del permiso debe ser positiva");
    }

    public List<DigitalDeliveryResponseDTO> getMyDeliveries(String email, Long orderId) {
        UserModel buyer = workflow.user(email);
        orders.getOrderById(orderId)
                .filter(
                        order ->
                                order.getUserOrder() != null
                                        && order.getUserOrder().getId() == buyer.getId())
                .orElseThrow(ResourceNotFoundException::new);
        return deliveries.getByOrderId(orderId).stream()
                .map(this::describe)
                .toList();
    }

    public List<DigitalDeliveryResponseDTO> getAdminDeliveries(String email, Long orderId) {
        workflow.staff(email);
        orders.getOrderById(orderId).orElseThrow(ResourceNotFoundException::new);
        return deliveries.getByOrderId(orderId).stream()
                .map(this::describe)
                .toList();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void enablePaidOrder(Order order) {
        workflow.requirePaid(order);
        Set<Long> existing = new HashSet<>();
        boolean enabled = false;
        deliveries
                .getByOrderId(order.getIdOrder())
                .forEach(delivery -> existing.add(delivery.getOrderItem().getIdOrderItem()));
        for (OrderItem item : order.getItemsOrder()) {
            if (!(item.getProductOrderItem() instanceof ProductDigital)
                    || item.getRefundRequestedQuantity() > 0
                    || item.getFulfillmentQuantity() <= 0
                    || existing.contains(item.getIdOrderItem())) continue;
            if (item.getDigitalDownloadLink() == null || item.getDigitalDownloadLink().isBlank()) {
                throw new BusinessConflictException(
                        "La compra digital requiere configurar su contenido historico");
            }
            DigitalDelivery delivery = new DigitalDelivery();
            delivery.setOrderItem(item);
            delivery.setSourceUrl(item.getDigitalDownloadLink());
            delivery.setStatus(DigitalDeliveryStatus.AVAILABLE);
            delivery.setEnabledAt(LocalDateTime.now());
            deliveries.save(delivery);
            enabled = true;
        }
        if (enabled && order.getUserOrder() != null) {
            events.publishEvent(new DigitalDownloadReady(
                    order.getUserOrder().getEmail(), order.getIdOrder()));
        }
    }

    record DigitalDownloadReady(String email, Long orderId) {}

    @Transactional(propagation = Propagation.MANDATORY)
    public void revokeOrder(Order order) {
        for (DigitalDelivery delivery : deliveries.getByOrderId(order.getIdOrder())) {
            delivery.setStatus(DigitalDeliveryStatus.REVOKED);
            delivery.setRevokedAt(LocalDateTime.now());
            invalidateToken(delivery);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void revokeItems(Order order, Set<Long> itemIds) {
        for (DigitalDelivery delivery : deliveries.getByOrderId(order.getIdOrder())) {
            if (!itemIds.contains(delivery.getOrderItem().getIdOrderItem())) continue;
            delivery.setStatus(DigitalDeliveryStatus.REVOKED);
            delivery.setRevokedAt(LocalDateTime.now());
            invalidateToken(delivery);
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void restorePaidOrderAccess(Order order) {
        workflow.requirePaid(order);
        enablePaidOrder(order);
        for (DigitalDelivery delivery : deliveries.getByOrderId(order.getIdOrder())) {
            if (delivery.getStatus() != DigitalDeliveryStatus.REVOKED
                    || delivery.getOrderItem().getRefundRequestedQuantity() > 0
                    || delivery.getOrderItem().getFulfillmentQuantity() <= 0) continue;
            delivery.setStatus(
                    delivery.getAttemptCount() < limit(delivery)
                            ? DigitalDeliveryStatus.AVAILABLE
                            : DigitalDeliveryStatus.USED);
            delivery.setRevokedAt(null);
            invalidateToken(delivery);
        }
    }

    @Transactional
    public DownloadTokenResponseDTO issueToken(String email, Long id) {
        DigitalDelivery delivery = workflow.lockForBuyer(email, id, true).delivery();
        requireDownloadAvailable(delivery);
        files.validateSource(delivery.getSourceUrl());
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        delivery.setTokenHash(hash(token));
        LocalDateTime tokenExpiry = LocalDateTime.now().plusMinutes(tokenMinutes);
        LocalDateTime deadline = deadline(delivery);
        delivery.setTokenExpiresAt(tokenExpiry.isBefore(deadline) ? tokenExpiry : deadline);
        DownloadTokenResponseDTO response = mapper.map(delivery, DownloadTokenResponseDTO.class);
        response.setToken(token);
        return response;
    }

    @Transactional
    public DownloadGrant claim(String email, Long id, String token) {
        var locked = workflow.lockForBuyer(email, id, true);
        DigitalDelivery delivery = locked.delivery();
        requireDownloadAvailable(delivery);
        if (delivery.getTokenHash() == null
                || delivery.getTokenExpiresAt() == null
                || !delivery.getTokenExpiresAt().isAfter(LocalDateTime.now())
                || token == null
                || token.length() > 128
                || !MessageDigest.isEqual(
                        delivery.getTokenHash().getBytes(StandardCharsets.US_ASCII),
                        hash(token).getBytes(StandardCharsets.US_ASCII))) {
            throw new BusinessConflictException(
                    "Permiso de descarga invalido, vencido o utilizado");
        }
        files.validateSource(delivery.getSourceUrl());
        delivery.setAttemptedAt(LocalDateTime.now());
        delivery.setAttemptCount(Math.incrementExact(delivery.getAttemptCount()));
        if (delivery.getAttemptCount() >= limit(delivery)) {
            delivery.setStatus(DigitalDeliveryStatus.USED);
        }
        invalidateToken(delivery);
        workflow.audit(
                delivery,
                locked.actor(),
                "DIGITAL_DOWNLOAD_ATTEMPT",
                "AVAILABLE",
                delivery.getStatus().name(),
                "Inicio de una descarga autorizada");
        var item = delivery.getOrderItem();
        return new DownloadGrant(delivery.getId(), delivery.getSourceUrl(),
                item.getOrder().getIdOrder(), item.getIdOrderItem());
    }

    @Transactional
    public void reopen(String email, Long id, String reason) {
        String motive = workflow.requireReason(reason);
        var locked = workflow.lockForStaff(email, id);
        DigitalDelivery delivery = locked.delivery();
        if (delivery.getStatus() == DigitalDeliveryStatus.REVOKED
                || (remaining(delivery) > 0 && !expired(delivery)))
            throw new BusinessConflictException(
                    "Solo puede rehabilitar una descarga agotada o vencida de un pedido pagado");
        String previous = delivery.getStatus().name();
        delivery.setDownloadLimit(Math.incrementExact(delivery.getAttemptCount()));
        delivery.setAccessDeadline(LocalDateTime.now().plusDays(7));
        delivery.setStatus(DigitalDeliveryStatus.AVAILABLE);
        invalidateToken(delivery);
        workflow.audit(delivery, locked.actor(), "DIGITAL_DOWNLOAD_REOPEN", previous, "AVAILABLE", motive);
    }

    @Transactional
    public void restoreFailedDownload(Long id) {
        DigitalDelivery delivery = workflow.lockForRecovery(id);
        if (delivery.getAttemptCount() == 0) return;
        delivery.setAttemptCount(delivery.getAttemptCount() - 1);
        if (delivery.getStatus() == DigitalDeliveryStatus.USED) {
            delivery.setStatus(DigitalDeliveryStatus.AVAILABLE);
        }
    }

    private int limit(DigitalDelivery delivery) {
        return delivery.getDownloadLimit() == null ? 2 : delivery.getDownloadLimit();
    }

    private int remaining(DigitalDelivery delivery) {
        return Math.max(0, limit(delivery) - delivery.getAttemptCount());
    }

    private LocalDateTime deadline(DigitalDelivery delivery) {
        return delivery.getAccessDeadline() == null
                ? delivery.getEnabledAt().plusDays(7)
                : delivery.getAccessDeadline();
    }

    private boolean expired(DigitalDelivery delivery) {
        return !deadline(delivery).isAfter(LocalDateTime.now());
    }

    private void requireDownloadAvailable(DigitalDelivery delivery) {
        if (delivery.getStatus() == DigitalDeliveryStatus.REVOKED)
            throw new BusinessConflictException("El acceso a la descarga fue revocado");
        if (expired(delivery))
            throw new BusinessConflictException("El plazo de descarga vencio");
        if (remaining(delivery) == 0)
            throw new BusinessConflictException("No quedan descargas disponibles");
    }

    private DigitalDeliveryResponseDTO describe(DigitalDelivery delivery) {
        var response = mapper.map(delivery, DigitalDeliveryResponseDTO.class);
        response.setExpired(expired(delivery));
        response.setAccessExpiresAt(deadline(delivery));
        response.setDownloadsRemaining(remaining(delivery));
        response.setFirstDownloadedAt(delivery.getFirstDownloadedAt());
        if (delivery.getStatus() != DigitalDeliveryStatus.REVOKED) {
            response.setStatus(remaining(delivery) > 0
                    ? DigitalDeliveryStatus.AVAILABLE : DigitalDeliveryStatus.USED);
        }
        return response;
    }

    private void invalidateToken(DigitalDelivery delivery) {
        delivery.setTokenHash(null);
        delivery.setTokenExpiresAt(null);
    }

    private String hash(String token) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 no disponible", exception);
        }
    }

    public record DownloadGrant(Long deliveryId, String sourceUrl, Long orderId, Long orderItemId) {
        public DownloadGrant(Long deliveryId, String sourceUrl) {
            this(deliveryId, sourceUrl, null, null);
        }
    }
}
