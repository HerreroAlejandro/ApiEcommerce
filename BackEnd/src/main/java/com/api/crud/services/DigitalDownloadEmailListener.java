package com.api.crud.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class DigitalDownloadEmailListener {
    private static final Logger logger = LoggerFactory.getLogger(DigitalDownloadEmailListener.class);

    private final EmailService email;

    public DigitalDownloadEmailListener(EmailService email) {
        this.email = email;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void send(DigitalOrderAccessService.DigitalDownloadReady event) {
        try {
            email.sendEmail(
                    event.email(),
                    "Descargas disponibles para tu pedido #" + event.orderId(),
                    "Ya podés descargar tus productos digitales. Iniciá sesión en la tienda, "
                            + "abrí Mis pedidos y seleccioná el pedido #" + event.orderId() + ".");
        } catch (RuntimeException exception) {
            logger.warn("No se pudo enviar el aviso de descarga del pedido {}", event.orderId());
        }
    }
}
