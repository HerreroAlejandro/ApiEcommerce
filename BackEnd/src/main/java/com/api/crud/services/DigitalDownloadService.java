package com.api.crud.services;

import com.api.crud.services.DigitalDeliveryService.DownloadGrant;

import jakarta.persistence.PersistenceException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;

@Service
public class DigitalDownloadService {

    private static final Logger log = LoggerFactory.getLogger(DigitalDownloadService.class);

    private final DigitalDeliveryService permissions;
    private final DigitalDeliveryCompletionService completion;

    public DigitalDownloadService(
            DigitalDeliveryService permissions, DigitalDeliveryCompletionService completion) {
        this.permissions = permissions;
        this.completion = completion;
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public void download(String email, Long id, String token, FileTransfer transfer) throws IOException {
        DownloadGrant grant = permissions.claim(email, id, token);
        try {
            transfer.send(grant);
        } catch (IOException | RuntimeException failure) {
            try {
                permissions.restoreFailedDownload(id);
            } catch (RuntimeException recoveryFailure) {
                failure.addSuppressed(recoveryFailure);
            }
            throw failure;
        }
        recordCompletion(email, id, grant);
    }

    private void recordCompletion(String email, Long id, DownloadGrant grant) {
        try {
            completion.completeDownload(email, id);
        } catch (DataAccessException | TransactionException | PersistenceException firstFailure) {
            try {
                completion.completeDownload(email, id);
            } catch (RuntimeException retryFailure) {
                log.error(
                        "Descarga enviada sin confirmacion registrada: pedido={}, articulo={}, entrega={}",
                        grant.orderId(), grant.orderItemId(), grant.deliveryId(), retryFailure);
            }
        }
    }

    @FunctionalInterface
    public interface FileTransfer {

        void send(DownloadGrant grant) throws IOException;
    }
}
