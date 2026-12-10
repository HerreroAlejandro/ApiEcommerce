package com.api.crud.services;

import com.api.crud.models.enums.ProviderPaymentState;
import com.api.crud.config.MercadoPagoProperties;
import com.api.crud.exceptions.BusinessConflictException;
import com.api.crud.exceptions.ExternalServiceException;
import com.api.crud.exceptions.RefundRejectedException;
import com.api.crud.models.entity.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.*;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

// hace las solicitudes a la API del proveedor.
@Component
public class MercadoPagoClient implements CheckoutGateway, CheckoutRequestFactory,
        PaymentOrderReader, RefundGateway, ChargebackGateway {

    private static final Logger log = LoggerFactory.getLogger(MercadoPagoClient.class);

    private static final List<String> DIAGNOSTIC_FIELDS =
            List.of(
                    "expiration_time",
                    "total_amount",
                    "processing_mode",
                    "capture_mode",
                    "external_reference",
                    "not_allowed_types",
                    "not_allowed_ids",
                    "payer",
                    "items");

    private final MercadoPagoProperties properties;

    private final ObjectMapper mapper;

    private volatile List<String> excludedTypes;

    private volatile Instant methodsExpireAt = Instant.EPOCH;

    private final HttpClient http =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();

    public MercadoPagoClient(MercadoPagoProperties properties, ObjectMapper mapper) {
        this.properties = properties;
        this.mapper = mapper;
    }

    @Override
    public CheckoutOrder createOrder(CheckoutRequest checkout) {
        properties.requireEnabled();
        JsonNode payload;
        try {
            if (checkout.body() == null) throw unavailable();
            payload = mapper.readTree(checkout.body());
        } catch (IOException exception) {
            throw unavailable();
        }
        JsonNode result = request("POST", "/v1/orders", payload, checkout.reference());
        String url = text(result, "checkout_url");
        if (url == null || !trustedCheckoutUrl(url)) throw unavailable();
        String id = requiredText(result, "id");
        requireOrderId(id);
        if (!"online".equals(requiredText(result, "type"))
                || !"manual".equals(requiredText(result, "processing_mode"))
                || id.startsWith("ORDTST") == checkout.liveMode()
                || !checkout.reference().equals(requiredText(result, "external_reference"))
                || !checkout.collectorId().equals(requiredText(result, "user_id"))
                || !checkout.currency().equals(requiredText(result, "currency"))
                || checkout.amount().compareTo(decimal(result, "total_amount")) != 0) {
            throw unavailable();
        }
        return new CheckoutOrder(id, url);
    }

    @Override
    public String prepareOrderRequest(PaymentCheckout checkout, List<String> excludedPaymentTypes) {
        properties.requireEnabled();
        return orderBody(checkout, excludedPaymentTypes).toString();
    }

    @Override
    public RefundReceipt refundPayment(RefundRequest refund) {
        properties.requireEnabled();
        requireOrderId(refund.providerOrderId());
        String paymentId = refund.paymentId();
        if (!paymentId.matches("PAY[A-Z0-9]{1,61}") || refund.amount().signum() <= 0)
            throw unavailable();
        ObjectNode body = mapper.createObjectNode();
        body.putArray("transactions")
                .addObject()
                .put("id", paymentId)
                .put("amount", refund.amount().toPlainString());
        JsonNode response =
                request(
                        "POST",
                        "/v1/orders/" + refund.providerOrderId() + "/refund",
                        body,
                        refund.attemptId());
        if (!refund.providerOrderId().equals(requiredText(response, "id"))) throw unavailable();
        for (JsonNode result : response.path("transactions").path("refunds")) {
            if (paymentId.equals(text(result, "transaction_id"))
                    && decimal(result, "amount").compareTo(refund.amount()) == 0) {
                String id = requiredText(result, "id");
                if (!id.matches("REF[A-Z0-9]{1,61}")) throw unavailable();
                // Acceptance is not confirmation: GET Orders/webhook verifies the final state.
                return new RefundReceipt(id);
            }
        }
        throw unavailable();
    }

    @Override
    public VerifiedChargeback getChargeback(String caseId) {
        properties.requireEnabled();
        if (caseId == null || !caseId.matches("[0-9]{1,30}")) throw unavailable();
        JsonNode result = request("GET", "/v1/chargebacks/" + caseId, null, null);
        try {
            if (!caseId.equals(requiredText(result, "id"))
                    || !result.path("live_mode").isBoolean()
                    || result.path("live_mode").asBoolean() != properties.isLiveMode()
                    || !result.path("payments").isArray()
                    || result.path("payments").isEmpty()) throw unavailable();
            Set<String> ids = new HashSet<>();
            for (JsonNode id : result.path("payments")) {
                if (!id.isValueNode()
                        || !id.asText().matches("[0-9]{1,30}")
                        || !ids.add(id.asText())) throw unavailable();
            }
            JsonNode coverage = result.path("coverage_applied");
            if (!coverage.isMissingNode() && !coverage.isNull() && !coverage.isBoolean())
                throw unavailable();
            String documentation = requiredText(result, "documentation_status");
            String reason = requiredText(result, "reason");
            Instant updated = instant(result, "date_last_updated");
            if (documentation.length() > 40
                    || reason.length() > 100
                    || updated == null
                    || updated.isAfter(Instant.now().plusSeconds(60))) throw unavailable();
            return new VerifiedChargeback(
                    caseId,
                    Set.copyOf(ids),
                    requiredText(result, "currency"),
                    decimal(result, "amount"),
                    result.path("live_mode").asBoolean(),
                    coverage.isBoolean() ? coverage.asBoolean() : null,
                    documentation,
                    reason,
                    updated,
                    instant(result, "date_documentation_deadline"));
        } catch (IllegalArgumentException | DateTimeException exception) {
            throw unavailable();
        }
    }

    private ObjectNode orderBody(PaymentCheckout checkout, List<String> excludedPaymentTypes) {
        ObjectNode body = mapper.createObjectNode();
        body.put("type", "online");
        body.put("processing_mode", "manual");
        body.put("capture_mode", "automatic");
        body.put("total_amount", checkout.getAmount().toPlainString());
        // Fixed across retries: the same idempotency key must have the same request body.
        long remainingSeconds =
                Duration.between(checkout.getCreatedAt(), checkout.getExpiresAt()).getSeconds();
        if (remainingSeconds <= 0) {
            throw new BusinessConflictException(
                    "La reserva no tiene tiempo disponible para iniciar el pago");
        }
        // Avoid fractional seconds: provider validation rejects the microsecond precision
        // returned by Duration.toString() for timestamps persisted as DATETIME(6).
        body.put("expiration_time", Duration.ofSeconds(remainingSeconds).toString());
        ArrayNode items = body.putArray("items");
        for (OrderItem item : checkout.getOrder().getItemsOrder()) {
            items.addObject()
                    .put("external_code", item.getIdOrderItem().toString())
                    .put("title", item.getProductName())
                    .put("quantity", item.getAmountOrderItem())
                    .put("unit_price", item.getPriceOrderItem().toPlainString());
        }
        BigDecimal shipping = checkout.getOrder().getShippingCost();
        if (shipping != null && shipping.signum() > 0) {
            items.addObject()
                    .put("external_code", "shipping")
                    .put("title", "Envio")
                    .put("quantity", 1)
                    .put("unit_price", shipping.toPlainString());
        }
        body.put("external_reference", checkout.getReference());
        ObjectNode config = body.putObject("config");
        ArrayNode excluded = config.putObject("payment_method").putArray("not_allowed_types");
        for (String type : excludedPaymentTypes) excluded.add(type);
        ObjectNode online = config.putObject("online");
        online.putObject("retries").put("allowed", true);
        if (!properties.getReturnUrl().isBlank()) {
            online.put("success_url", properties.getReturnUrl() + "?result=success");
            online.put("pending_url", properties.getReturnUrl() + "?result=pending");
            online.put("failure_url", properties.getReturnUrl() + "?result=failure");
            online.put("auto_return", "approved");
        }
        return body;
    }

    @Override
    public synchronized List<String> getExcludedPaymentTypes() {
        properties.requireEnabled();
        if (excludedTypes != null && methodsExpireAt.isAfter(Instant.now())) return excludedTypes;
        JsonNode methods = request("GET", "/v1/payment_methods", null, null);
        if (!methods.isArray()) throw unavailable();
        Set<String> allowed = Set.of("credit_card", "debit_card", "account_money");
        Set<String> excluded = new TreeSet<>(List.of("ticket", "atm", "bank_transfer"));
        for (JsonNode method : methods) {
            String type = requiredText(method, "payment_type_id");
            if ("digital_wallet".equals(type)) type = "wallet";
            if (!allowed.contains(type)) excluded.add(type);
        }
        excludedTypes = List.copyOf(excluded);
        methodsExpireAt = Instant.now().plusSeconds(300);
        return excludedTypes;
    }

    @Override
    public VerifiedOrder getOrder(String id) {
        properties.requireEnabled();
        requireOrderId(id);
        JsonNode result = request("GET", "/v1/orders/" + id, null, null);
        if (!id.equals(requiredText(result, "id"))) throw unavailable();
        if (!"online".equals(requiredText(result, "type"))
                || !"manual".equals(requiredText(result, "processing_mode"))) throw unavailable();
        try {
            String reference = requiredText(result, "external_reference");
            String collector = requiredText(result, "user_id");
            String currency = requiredText(result, "currency");
            BigDecimal amount = decimal(result, "total_amount");
            Instant updated = instant(result, "last_updated_date");
            if (updated == null) throw unavailable();
            // Test orders have the ORDTST prefix; the GET response need not include live_mode.
            boolean live = !id.startsWith("ORDTST");
            if (result.has("live_mode")
                    && (!result.path("live_mode").isBoolean()
                            || result.path("live_mode").asBoolean() != live)) throw unavailable();
            List<VerifiedPayment> payments = new ArrayList<>();
            Set<String> unsettledRefundPaymentIds = new HashSet<>();
            JsonNode transactions = result.path("transactions");
            for (String field : List.of("payments", "refunds", "chargebacks")) {
                JsonNode entries = transactions.path(field);
                if (!entries.isMissingNode() && !entries.isArray()) throw unavailable();
            }
            JsonNode attempts = transactions.path("payments");
            if (attempts.isEmpty()
                    && !"created".equals(text(result, "status"))
                    && !"canceled".equals(text(result, "status"))) throw unavailable();
            Set<String> seen = new HashSet<>();
            for (JsonNode attempt : attempts) {
                String paymentId = requiredText(attempt, "id");
                if (!paymentId.matches("PAY[A-Z0-9]{1,61}") || !seen.add(paymentId))
                    throw unavailable();
                BigDecimal refunded = BigDecimal.ZERO.setScale(2);
                Set<String> confirmedRefundIds = new HashSet<>();
                Set<String> refundIds = new HashSet<>();
                for (JsonNode refund : transactions.path("refunds")) {
                    if (!refundIds.add(requiredText(refund, "id"))) throw unavailable();
                    if (paymentId.equals(text(refund, "transaction_id"))
                            && !"processed".equals(text(refund, "status"))) {
                        unsettledRefundPaymentIds.add(paymentId);
                    }
                    if (paymentId.equals(text(refund, "transaction_id"))
                            && "processed".equals(text(refund, "status"))) {
                        refunded = refunded.add(decimal(refund, "amount"));
                        confirmedRefundIds.add(requiredText(refund, "id"));
                    }
                }
                if (("partially_refunded".equals(text(attempt, "status_detail"))
                                || "refunded".equals(text(attempt, "status")))
                        && refunded.signum() == 0) throw unavailable();
                String statusDetail = text(attempt, "status_detail");
                ProviderPaymentState state = normalizedState(attempt, statusDetail);
                BigDecimal paymentAmount = decimal(attempt, "amount");
                if (refunded.signum() > 0 && refunded.compareTo(paymentAmount) == 0)
                    state = ProviderPaymentState.REFUNDED;
                Set<String> caseIds = new HashSet<>();
                boolean unidentifiedChargeback = false;
                for (JsonNode chargeback : transactions.path("chargebacks")) {
                    if (!paymentId.equals(text(chargeback, "transaction_id"))) continue;
                    String caseId = text(chargeback, "case_id");
                    if (caseId != null) {
                        if (!caseId.matches("[0-9]{1,30}")) throw unavailable();
                        caseIds.add(caseId);
                    } else unidentifiedChargeback = true;
                }
                // Identified historical cases are evaluated by the chargeback lifecycle.
                // Their continued presence must not hide a later credit/refund of the payment.
                if (unidentifiedChargeback
                        || (!caseIds.isEmpty() && state != ProviderPaymentState.APPROVED
                                && state != ProviderPaymentState.REFUNDED))
                    state = chargebackState(statusDetail);
                String numericReference = text(attempt, "reference_id");
                if (numericReference == null)
                    numericReference = text(attempt.path("reference"), "id");
                if (numericReference != null && !numericReference.matches("[0-9]{1,30}"))
                    numericReference = null;
                // No precise approval time is guaranteed in Orders. Use its canonical update
                // time conservatively; a first confirmation after expiry requires review.
                Instant approved = instant(attempt, "date_approved");
                if (approved == null && state == ProviderPaymentState.APPROVED) approved = updated;
                if (statusDetail != null && statusDetail.length() > 40) throw unavailable();
                payments.add(
                        new VerifiedPayment(
                                paymentId,
                                reference,
                                collector,
                                currency,
                                paymentAmount,
                                refunded,
                                state.storedCode(),
                                text(attempt.path("payment_method"), "type"),
                                text(attempt.path("payment_method"), "id"),
                                approved,
                                updated,
                                live,
                                Set.copyOf(confirmedRefundIds),
                                statusDetail,
                                numericReference,
                                Set.copyOf(caseIds),
                                state));
            }
            return new VerifiedOrder(
                    id,
                    reference,
                    collector,
                    currency,
                    amount,
                    live,
                    List.copyOf(payments),
                    Set.copyOf(unsettledRefundPaymentIds));
        } catch (IllegalArgumentException | DateTimeException exception) {
            throw unavailable();
        }
    }

    private ProviderPaymentState normalizedState(JsonNode payment, String detail) {
        return switch (requiredText(payment, "status")) {
            case "processed" -> "accredited".equals(detail) || "partially_refunded".equals(detail)
                    ? ProviderPaymentState.APPROVED : ProviderPaymentState.UNKNOWN;
            case "created" -> ProviderPaymentState.PENDING;
            case "processing", "in_review" -> ProviderPaymentState.PROCESSING;
            case "action_required" -> "waiting_capture".equals(detail)
                    ? ProviderPaymentState.AUTHORIZED : ProviderPaymentState.PENDING;
            case "failed" -> ProviderPaymentState.REJECTED;
            case "canceled", "expired" -> ProviderPaymentState.CANCELLED;
            case "refunded" -> ProviderPaymentState.REFUNDED;
            case "charged_back" -> chargebackState(detail);
            default -> ProviderPaymentState.UNKNOWN;
        };
    }

    private ProviderPaymentState chargebackState(String detail) {
        return "reimbursed".equals(detail)
                ? ProviderPaymentState.REIMBURSED_CHARGEBACK : ProviderPaymentState.CHARGEBACK;
    }

    private void requireOrderId(String id) {
        if (id == null || !id.matches("ORD[A-Z0-9]{1,61}")) throw unavailable();
    }

    private BigDecimal decimal(JsonNode node, String field) {
        String value = requiredText(node, field);
        BigDecimal number;
        try {
            number = new BigDecimal(value);
        } catch (NumberFormatException exception) {
            throw unavailable();
        }
        if (number.signum() < 0
                || number.stripTrailingZeros().scale() > 2
                || number.precision() - number.scale() > 14) throw unavailable();
        return number.setScale(2);
    }

    private Instant instant(JsonNode node, String field) {
        String value = text(node, field);
        return value == null
                ? null
                : OffsetDateTime.parse(value).toInstant().truncatedTo(ChronoUnit.MICROS);
    }

    protected JsonNode request(String method, String path, JsonNode body, String key) {
        try {
            HttpRequest.Builder builder =
                    HttpRequest.newBuilder(URI.create("https://api.mercadopago.com" + path))
                            .timeout(Duration.ofSeconds(15))
                            .header("Authorization", "Bearer " + properties.getAccessToken());
            if (path.startsWith("/v1/chargebacks/"))
                builder.header("X-Caller-Id", properties.getCollectorId());
            if (body == null) builder.GET();
            else {
                builder.header("Content-Type", "application/json");
                builder.header("X-Idempotency-Key", key);
                builder.POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)));
            }
            HttpResponse<String> response = send(builder.build());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                logProviderFailure(method, path, response);
                if ("POST".equals(method) && path.matches("/v1/orders/ORD[A-Z0-9]{1,61}/refund")) {
                    String code = refundRejectionCode(response);
                    if (code != null) throw refundRejection(code);
                }
                throw unavailable();
            }
            JsonNode parsed = mapper.readTree(response.body());
            if (parsed == null || (!parsed.isObject() && !parsed.isArray())) throw unavailable();
            return parsed;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("Mercado Pago: solicitud interrumpida, metodo={}, ruta={}", method, path);
            throw unavailable();
        } catch (IOException exception) {
            log.warn(
                    "Mercado Pago: fallo de comunicacion o respuesta, metodo={}, ruta={}, tipo={}",
                    method,
                    path,
                    exception.getClass().getSimpleName());
            throw unavailable();
        }
    }

    protected HttpResponse<String> send(HttpRequest request)
            throws IOException, InterruptedException {
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private RefundRejectedException refundRejection(String code) {
        String description =
                switch (code) {
                    case "refund_amount_exceeds" ->
                            "El importe solicitado supera el disponible para reembolso";
                    case "transaction_not_found" ->
                            "Mercado Pago rechazo el identificador de la transaccion";
                    case "cannot_refund_order" ->
                            "Mercado Pago no permite reembolsar la orden en su estado actual";
                    default ->
                            throw new ExternalServiceException(
                                    "El rechazo del reembolso requiere revision");
                };
        return new RefundRejectedException(code, description);
    }

    private String refundRejectionCode(HttpResponse<String> response) {
        String expected =
                switch (response.statusCode()) {
                    case 400 -> "refund_amount_exceeds";
                    case 404 -> "transaction_not_found";
                    case 409 -> "cannot_refund_order";
                    default -> null;
                };
        if (expected == null) return null;
        try {
            JsonNode error = mapper.readTree(response.body());
            if (error == null || !error.isObject()) return null;
            Set<String> codes = new HashSet<>();
            addDiagnosticCode(codes, error.path("error"));
            addDiagnosticCode(codes, error.path("code"));
            for (String collection : List.of("cause", "errors")) {
                for (JsonNode cause : error.path(collection)) {
                    addDiagnosticCode(codes, cause.path("code"));
                    addDiagnosticCode(codes, cause.path("error"));
                }
            }
            Set<String> allowed = Set.of(expected, "bad_request", "not_found", "conflict");
            return codes.contains(expected) && allowed.containsAll(codes) ? expected : null;
        } catch (IOException exception) {
            return null;
        }
    }

    private void logProviderFailure(String method, String path, HttpResponse<String> response) {
        Set<String> codes = new TreeSet<>();
        Set<String> fields = new TreeSet<>();
        try {
            JsonNode error = mapper.readTree(response.body());
            if (error != null && error.isObject()) {
                addDiagnosticCode(codes, error.path("error"));
                addDiagnosticCode(codes, error.path("code"));
                for (String collection : List.of("cause", "errors")) {
                    for (JsonNode cause : error.path(collection)) {
                        addDiagnosticCode(codes, cause.path("code"));
                        addDiagnosticCode(codes, cause.path("error"));
                    }
                }
                // Only known field names are retained, never provider messages or payload values.
                String description = error.toString();
                for (String field : DIAGNOSTIC_FIELDS) {
                    if (description.contains(field)) fields.add(field);
                }
            }
        } catch (IOException ignored) {
            // An HTML/plain-text error must not expose its response body in the log.
        }
        String requestId =
                response.headers()
                        .firstValue("x-request-id")
                        .filter(value -> value.matches("[A-Za-z0-9-]{1,128}"))
                        .orElse("no_disponible");
        log.warn(
                "Mercado Pago rechazo la solicitud: metodo={}, ruta={}, HTTP={}, codigos={},"
                        + " campos={}, requestId={}",
                method,
                path,
                response.statusCode(),
                codes,
                fields,
                requestId);
    }

    private void addDiagnosticCode(Set<String> codes, JsonNode value) {
        if (codes.size() < 10 && value.isValueNode() && value.asText().matches("[a-z0-9_]{1,64}"))
            codes.add(value.asText());
    }

    private boolean trustedCheckoutUrl(String url) {
        try {
            URI uri = URI.create(url);
            String host = uri.getHost();
            return "https".equalsIgnoreCase(uri.getScheme())
                    && uri.getUserInfo() == null
                    && host != null
                    && (host.equals("mercadopago.com")
                            || host.endsWith(".mercadopago.com")
                            || host.equals("mercadopago.com.ar")
                            || host.endsWith(".mercadopago.com.ar"));
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() ? null : value.asText();
    }

    private String requiredText(JsonNode node, String field) {
        String value = text(node, field);
        if (value == null || value.isBlank()) throw unavailable();
        return value;
    }

    private ExternalServiceException unavailable() {
        return new ExternalServiceException("No se pudo completar la operacion con Mercado Pago");
    }
}
