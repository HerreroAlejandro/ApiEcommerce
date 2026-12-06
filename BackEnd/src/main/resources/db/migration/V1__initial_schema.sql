
/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `account_status_audit` (
  `actorUserId` bigint NOT NULL,
  `createdAt` datetime(6) NOT NULL,
  `id` bigint NOT NULL AUTO_INCREMENT,
  `userId` bigint NOT NULL,
  `reason` varchar(500) NOT NULL,
  `source` varchar(255) NOT NULL,
  `newStatus` enum('PENDING_VERIFICATION','ACTIVE','DEACTIVATED','BLOCKED') NOT NULL,
  `previousStatus` enum('PENDING_VERIFICATION','ACTIVE','DEACTIVATED','BLOCKED') NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `accountrecoverytoken` (
  `used` bit(1) NOT NULL,
  `createdAt` datetime(6) DEFAULT NULL,
  `expirationDate` datetime(6) DEFAULT NULL,
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint DEFAULT NULL,
  `token` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FK3e73tefreu3crr42wnt2n5ieq` (`user_id`),
  CONSTRAINT `FK3e73tefreu3crr42wnt2n5ieq` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `cart_change_audit` (
  `newAmount` int NOT NULL,
  `previousAmount` int NOT NULL,
  `actorUserId` bigint NOT NULL,
  `cartId` bigint NOT NULL,
  `createdAt` datetime(6) NOT NULL,
  `id` bigint NOT NULL AUTO_INCREMENT,
  `productId` bigint DEFAULT NULL,
  `targetUserId` bigint NOT NULL,
  `reason` varchar(500) NOT NULL,
  `action` varchar(255) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `cart_items` (
  `amountCartItem` int DEFAULT NULL,
  `cart_id` bigint DEFAULT NULL,
  `idCartItem` bigint NOT NULL AUTO_INCREMENT,
  `product_id` bigint DEFAULT NULL,
  `version` bigint DEFAULT NULL,
  PRIMARY KEY (`idCartItem`),
  UNIQUE KEY `uk_cart_item_product` (`cart_id`,`product_id`),
  KEY `FK1re40cjegsfvw58xrkdp6bac6` (`product_id`),
  CONSTRAINT `FK1re40cjegsfvw58xrkdp6bac6` FOREIGN KEY (`product_id`) REFERENCES `products` (`idProduct`),
  CONSTRAINT `FKpcttvuq4mxppo8sxggjtn5i2c` FOREIGN KEY (`cart_id`) REFERENCES `carts` (`idCart`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `carts` (
  `active` bit(1) NOT NULL,
  `creationDate` date NOT NULL,
  `idCart` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint NOT NULL,
  `version` bigint DEFAULT NULL,
  PRIMARY KEY (`idCart`),
  UNIQUE KEY `UK_64t7ox312pqal3p7fg9o503c2` (`user_id`),
  CONSTRAINT `FKb5o626f86h46m4s7ms6ginnop` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `chargeback_cases` (
  `amount` decimal(16,2) DEFAULT NULL,
  `coverageApplied` bit(1) DEFAULT NULL,
  `currency` varchar(3) DEFAULT NULL,
  `grouped` bit(1) NOT NULL,
  `detectedAt` datetime(6) NOT NULL,
  `documentationDeadline` datetime(6) DEFAULT NULL,
  `id` bigint NOT NULL AUTO_INCREMENT,
  `lastActorUserId` bigint DEFAULT NULL,
  `lastNoteAt` datetime(6) DEFAULT NULL,
  `payment_id` bigint NOT NULL,
  `providerUpdatedAt` datetime(6) DEFAULT NULL,
  `verifiedAt` datetime(6) DEFAULT NULL,
  `version` bigint DEFAULT NULL,
  `providerCaseId` varchar(30) NOT NULL,
  `documentationStatus` varchar(40) DEFAULT NULL,
  `providerReason` varchar(100) DEFAULT NULL,
  `lastAdminNote` varchar(500) DEFAULT NULL,
  `resolution` enum('OPEN','WON','LOST') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKnut1ydueigskq5ic3svhv434h` (`payment_id`,`providerCaseId`),
  CONSTRAINT `FK1n4osdxodffasrpk3sdcr524e` FOREIGN KEY (`payment_id`) REFERENCES `payments` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `digital_deliveries` (
  `attemptCount` int NOT NULL,
  `downloadLimit` int DEFAULT NULL,
  `accessDeadline` datetime(6) DEFAULT NULL,
  `attemptedAt` datetime(6) DEFAULT NULL,
  `enabledAt` datetime(6) NOT NULL,
  `firstDownloadedAt` datetime(6) DEFAULT NULL,
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_item_id` bigint NOT NULL,
  `revokedAt` datetime(6) DEFAULT NULL,
  `tokenExpiresAt` datetime(6) DEFAULT NULL,
  `version` bigint DEFAULT NULL,
  `tokenHash` varchar(64) DEFAULT NULL,
  `sourceUrl` varchar(200) NOT NULL,
  `status` enum('AVAILABLE','USED','REVOKED') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_bjelx9eg9dpdhyfi6goybmf8w` (`order_item_id`),
  CONSTRAINT `FKgyp165l3kakw96rd4f7dhpel5` FOREIGN KEY (`order_item_id`) REFERENCES `order_items` (`idOrderItem`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `email_verification_tokens` (
  `requestCount` int NOT NULL,
  `expiresAt` datetime(6) NOT NULL,
  `requestedAt` datetime(6) NOT NULL,
  `usedAt` datetime(6) DEFAULT NULL,
  `user_id` bigint NOT NULL,
  `windowStartedAt` datetime(6) NOT NULL,
  `tokenHash` varchar(64) NOT NULL,
  PRIMARY KEY (`user_id`),
  UNIQUE KEY `UK_idokl5tfrm4y5pw9hooltqwdp` (`tokenHash`),
  CONSTRAINT `FKi1c4mmamlb8keqt74k4lrtwhc` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `order_change_audit` (
  `actorUserId` bigint DEFAULT NULL,
  `createdAt` datetime(6) NOT NULL,
  `id` bigint NOT NULL AUTO_INCREMENT,
  `orderId` bigint NOT NULL,
  `reason` varchar(500) NOT NULL,
  `action` varchar(255) NOT NULL,
  `newValue` varchar(255) DEFAULT NULL,
  `previousValue` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `order_items` (
  `amountOrderItem` int DEFAULT NULL,
  `canceledQuantity` int NOT NULL DEFAULT '0',
  `priceOrderItem` decimal(10,2) DEFAULT NULL,
  `refundRequestedQuantity` int NOT NULL DEFAULT '0',
  `refundedQuantity` int NOT NULL DEFAULT '0',
  `idOrderItem` bigint NOT NULL AUTO_INCREMENT,
  `order_id` bigint NOT NULL,
  `product_id` bigint NOT NULL,
  `digitalDownloadLink` varchar(200) DEFAULT NULL,
  `productName` varchar(255) NOT NULL,
  PRIMARY KEY (`idOrderItem`),
  KEY `FKbioxgbv59vetrxe0ejfubep1w` (`order_id`),
  KEY `FKocimc7dtr037rh4ls4l95nlfi` (`product_id`),
  CONSTRAINT `FKbioxgbv59vetrxe0ejfubep1w` FOREIGN KEY (`order_id`) REFERENCES `orders` (`idOrder`),
  CONSTRAINT `FKocimc7dtr037rh4ls4l95nlfi` FOREIGN KEY (`product_id`) REFERENCES `products` (`idProduct`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `orders` (
  `itemsSubtotal` decimal(10,2) NOT NULL DEFAULT '0.00',
  `shippingCost` decimal(10,2) NOT NULL DEFAULT '0.00',
  `shippingCountryCode` varchar(2) DEFAULT NULL,
  `stockDeducted` tinyint(1) NOT NULL DEFAULT '0',
  `totalOrder` decimal(10,2) NOT NULL,
  `deliveredAt` datetime(6) DEFAULT NULL,
  `expiresAt` datetime(6) DEFAULT NULL,
  `idOrder` bigint NOT NULL AUTO_INCREMENT,
  `purchaseDateOrder` datetime(6) NOT NULL,
  `shippedAt` datetime(6) DEFAULT NULL,
  `storeCashierUserId` bigint DEFAULT NULL,
  `storeDeliveredAt` datetime(6) DEFAULT NULL,
  `storePaidAt` datetime(6) DEFAULT NULL,
  `storeRefundedAt` datetime(6) DEFAULT NULL,
  `storeRefundedBy` bigint DEFAULT NULL,
  `user_id` bigint DEFAULT NULL,
  `version` bigint DEFAULT NULL,
  `shippingPostalCode` varchar(20) DEFAULT NULL,
  `shippingStreetNumber` varchar(20) DEFAULT NULL,
  `shippingPhone` varchar(25) DEFAULT NULL,
  `storeCustomerPhone` varchar(25) DEFAULT NULL,
  `storeSaleReference` varchar(36) DEFAULT NULL,
  `carrier` varchar(60) DEFAULT NULL,
  `providerPaymentId` varchar(64) DEFAULT NULL,
  `storeSaleRequestHash` varchar(64) DEFAULT NULL,
  `shippingApartment` varchar(80) DEFAULT NULL,
  `shippingCity` varchar(80) DEFAULT NULL,
  `shippingRegion` varchar(80) DEFAULT NULL,
  `trackingNumber` varchar(80) DEFAULT NULL,
  `shippingRecipientName` varchar(100) DEFAULT NULL,
  `storeCustomerName` varchar(100) DEFAULT NULL,
  `storePaymentReference` varchar(100) DEFAULT NULL,
  `shippingStreet` varchar(120) DEFAULT NULL,
  `trackingUrl` varchar(200) DEFAULT NULL,
  `storeRefundReason` varchar(500) DEFAULT NULL,
  `deliveryMethod` enum('SHIPPING','STORE_PICKUP','DIGITAL_DOWNLOAD') NOT NULL DEFAULT 'SHIPPING',
  `orderStatus` enum('PENDING','CONFIRMED','SHIPPED','DELIVERED','CANCELED','EXPIRED') NOT NULL,
  `paymentStatus` enum('PENDING','PAID','PARTIALLY_REFUNDED','CHARGED_BACK','FAILED','REFUNDED','REVIEW') NOT NULL,
  `salesChannel` enum('ONLINE','IN_STORE') NOT NULL DEFAULT 'ONLINE',
  `storePaymentMethod` enum('CASH','CARD_TERMINAL') DEFAULT NULL,
  PRIMARY KEY (`idOrder`),
  UNIQUE KEY `UK_rvi9ve73hhsod942ostcml4ms` (`storeSaleReference`),
  KEY `idx_orders_expiration` (`orderStatus`,`paymentStatus`,`expiresAt`),
  KEY `FK32ql8ubntj5uh44ph9659tiih` (`user_id`),
  CONSTRAINT `FK32ql8ubntj5uh44ph9659tiih` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `passwordresettoken` (
  `used` bit(1) NOT NULL,
  `createdAt` datetime(6) DEFAULT NULL,
  `expirationDate` datetime(6) DEFAULT NULL,
  `id` bigint NOT NULL AUTO_INCREMENT,
  `user_id` bigint DEFAULT NULL,
  `token` varchar(255) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKg3fbfo1tc9louotgq5r940avr` (`user_id`),
  CONSTRAINT `FKg3fbfo1tc9louotgq5r940avr` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `payment_checkouts` (
  `amount` decimal(10,2) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `liveMode` bit(1) NOT NULL,
  `createdAt` datetime(6) NOT NULL,
  `expiresAt` datetime(6) NOT NULL,
  `order_id` bigint NOT NULL,
  `version` bigint DEFAULT NULL,
  `collectorId` varchar(30) NOT NULL,
  `reference` varchar(36) NOT NULL,
  `providerOrderId` varchar(64) DEFAULT NULL,
  `checkoutUrl` varchar(1000) DEFAULT NULL,
  `requestBody` longtext,
  PRIMARY KEY (`reference`),
  UNIQUE KEY `UK_joi91rwg10t2v6vf3816e22wp` (`order_id`),
  UNIQUE KEY `UK_2sqw268ix9baxschw9sqve0xd` (`providerOrderId`),
  CONSTRAINT `FKn03yqen9sp8nb5k9xxiy31knr` FOREIGN KEY (`order_id`) REFERENCES `orders` (`idOrder`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `payment_refund_attempts` (
  `attemptNumber` int NOT NULL,
  `actorUserId` bigint NOT NULL,
  `confirmedAt` datetime(6) DEFAULT NULL,
  `rejectedAt` datetime(6) DEFAULT NULL,
  `requestedAt` datetime(6) NOT NULL,
  `version` bigint DEFAULT NULL,
  `id` varchar(36) NOT NULL,
  `previousAttemptId` varchar(36) DEFAULT NULL,
  `refund_id` varchar(36) NOT NULL,
  `providerRefundId` varchar(64) DEFAULT NULL,
  `rejectionCode` varchar(64) DEFAULT NULL,
  `reason` varchar(500) NOT NULL,
  `rejectionReason` varchar(500) DEFAULT NULL,
  `status` enum('REQUESTED','PROCESSING','CONFIRMED','REJECTED') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK2lvrq06w11qgr2gusjt5nisma` (`refund_id`,`attemptNumber`),
  UNIQUE KEY `UK_kupripmemo7p296jrvuka6hi7` (`previousAttemptId`),
  UNIQUE KEY `UK_7c4bntt9neapp15u929xldwi0` (`providerRefundId`),
  CONSTRAINT `FKsb0f9coq5xu6a7s2sdvoqqc79` FOREIGN KEY (`refund_id`) REFERENCES `payment_refunds` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `payment_refunds` (
  `amount` decimal(16,2) NOT NULL,
  `attemptNumber` int NOT NULL DEFAULT '1',
  `itemized` tinyint(1) NOT NULL DEFAULT '0',
  `previouslyRefundedAmount` decimal(16,2) NOT NULL,
  `actorUserId` bigint NOT NULL,
  `confirmedAt` datetime(6) DEFAULT NULL,
  `payment_id` bigint NOT NULL,
  `rejectedAt` datetime(6) DEFAULT NULL,
  `requestedAt` datetime(6) NOT NULL,
  `version` bigint DEFAULT NULL,
  `currentAttemptId` varchar(36) DEFAULT NULL,
  `id` varchar(36) NOT NULL,
  `providerOrderId` varchar(64) NOT NULL,
  `providerRefundId` varchar(64) DEFAULT NULL,
  `rejectionCode` varchar(64) DEFAULT NULL,
  `reason` varchar(500) NOT NULL,
  `rejectionReason` varchar(500) DEFAULT NULL,
  `status` enum('REQUESTED','PROCESSING','CONFIRMED','REJECTED') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_nt4qamhbve0yb6hgf4153ra0g` (`providerRefundId`),
  KEY `FKlmc7kdgn3q7pa4njpxj5avsd4` (`payment_id`),
  CONSTRAINT `FKlmc7kdgn3q7pa4njpxj5avsd4` FOREIGN KEY (`payment_id`) REFERENCES `payments` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `payments` (
  `amount` decimal(16,2) NOT NULL,
  `currency` varchar(3) NOT NULL,
  `liveMode` bit(1) NOT NULL,
  `refundedAmount` decimal(16,2) NOT NULL,
  `acceptedAt` datetime(6) DEFAULT NULL,
  `approvedAt` datetime(6) DEFAULT NULL,
  `id` bigint NOT NULL AUTO_INCREMENT,
  `providerUpdatedAt` datetime(6) NOT NULL,
  `verifiedAt` datetime(6) NOT NULL,
  `version` bigint DEFAULT NULL,
  `collectorId` varchar(30) NOT NULL,
  `providerReferenceId` varchar(30) DEFAULT NULL,
  `checkout_reference` varchar(36) NOT NULL,
  `paymentType` varchar(40) DEFAULT NULL,
  `providerStatus` varchar(40) NOT NULL,
  `providerStatusDetail` varchar(40) DEFAULT NULL,
  `paymentMethod` varchar(50) DEFAULT NULL,
  `providerPaymentId` varchar(64) NOT NULL,
  `reviewReason` enum('NONE','AMOUNT_MISMATCH','CURRENCY_MISMATCH','COLLECTOR_MISMATCH','MODE_MISMATCH','LATE_APPROVAL','DUPLICATE_PAYMENT','PARTIAL_REFUND','CHARGEBACK','CHARGEBACK_LOST','UNSUPPORTED_METHOD','INVALID_PROVIDER_STATE') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_cl1p6oeqw3kb2tbxa9btidq3h` (`providerPaymentId`),
  UNIQUE KEY `UK_t94jky7fbibqe73720cfdvat5` (`providerReferenceId`),
  KEY `FKpw87hhdsrxetlj670jrtb41kg` (`checkout_reference`),
  CONSTRAINT `FKpw87hhdsrxetlj670jrtb41kg` FOREIGN KEY (`checkout_reference`) REFERENCES `payment_checkouts` (`reference`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `physical_return_lines` (
  `receivedQuantity` int NOT NULL,
  `restockedQuantity` int NOT NULL,
  `orderItemId` bigint NOT NULL,
  `return_id` bigint NOT NULL,
  UNIQUE KEY `UKjmqrycrh27ieft6xm629k0h26` (`return_id`,`orderItemId`),
  CONSTRAINT `FK6ncdycoqaaeo6gb9s8yc8a70b` FOREIGN KEY (`return_id`) REFERENCES `physical_returns` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `physical_returns` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `order_id` bigint NOT NULL,
  `requestedAt` datetime(6) NOT NULL,
  `requestedBy` bigint NOT NULL,
  `resolvedAt` datetime(6) DEFAULT NULL,
  `resolvedBy` bigint DEFAULT NULL,
  `version` bigint DEFAULT NULL,
  `reason` varchar(500) NOT NULL,
  `resolutionReason` varchar(500) DEFAULT NULL,
  `status` enum('REQUESTED','RECEIVED','WAIVED') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_51ffh0dhnmplyy4fawki62wy5` (`order_id`),
  CONSTRAINT `FKr420ponhll88tcq1w4owwpsl` FOREIGN KEY (`order_id`) REFERENCES `orders` (`idOrder`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `product_categories` (
  `active` bit(1) NOT NULL,
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(50) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_fl075bwasjwsxybk4x174befx` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `productdigital` (
  `idProduct` bigint NOT NULL,
  `license` varchar(50) DEFAULT NULL,
  `downloadLink` varchar(200) DEFAULT NULL,
  PRIMARY KEY (`idProduct`),
  CONSTRAINT `FKh7q9uvwm2kd9luncvixafc71a` FOREIGN KEY (`idProduct`) REFERENCES `products` (`idProduct`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `productphysical` (
  `stockProduct` int NOT NULL,
  `idProduct` bigint NOT NULL,
  PRIMARY KEY (`idProduct`),
  CONSTRAINT `FK6yjye9gpvj2tijrtgbkcyafi6` FOREIGN KEY (`idProduct`) REFERENCES `products` (`idProduct`),
  CONSTRAINT `productphysical_chk_1` CHECK ((`stockProduct` >= 0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `products` (
  `active` bit(1) DEFAULT NULL,
  `priceProduct` decimal(10,2) NOT NULL,
  `idProduct` bigint NOT NULL AUTO_INCREMENT,
  `version` bigint DEFAULT NULL,
  `nameProduct` varchar(30) DEFAULT NULL,
  `product_type` varchar(31) NOT NULL,
  `category` varchar(50) DEFAULT NULL,
  `description` varchar(200) DEFAULT NULL,
  `imageUrl` varchar(200) DEFAULT NULL,
  `type` enum('DIGITAL','PHYSICAL') NOT NULL,
  PRIMARY KEY (`idProduct`),
  UNIQUE KEY `UK_g05b34hk21vqruiiv8215qt3x` (`nameProduct`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `refund_item_allocations` (
  `quantity` int NOT NULL,
  `unitPrice` decimal(10,2) NOT NULL,
  `orderItemId` bigint NOT NULL,
  `refund_id` varchar(36) NOT NULL,
  UNIQUE KEY `UKlkryakqqnnmhl8qoyj60oebk5` (`refund_id`,`orderItemId`),
  CONSTRAINT `FK7yxafv75tm0tlbsthmhv6ueqn` FOREIGN KEY (`refund_id`) REFERENCES `payment_refunds` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `role` (
  `idRole` bigint NOT NULL AUTO_INCREMENT,
  `nameRole` varchar(20) NOT NULL,
  PRIMARY KEY (`idRole`),
  UNIQUE KEY `UK_iltw2vrgq1270elvuerhmwumf` (`nameRole`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `user_role_audit` (
  `actorUserId` bigint NOT NULL,
  `createdAt` datetime(6) NOT NULL,
  `id` bigint NOT NULL AUTO_INCREMENT,
  `userId` bigint NOT NULL,
  `newRoles` varchar(100) NOT NULL,
  `previousRoles` varchar(100) NOT NULL,
  `reason` varchar(500) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `user_roles` (
  `role_id` bigint NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`role_id`,`user_id`),
  KEY `FKhfh9dx7w3ubf1co1vdev94g3f` (`user_id`),
  CONSTRAINT `FKhfh9dx7w3ubf1co1vdev94g3f` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `FKrhfovtciq1l558cw6udg0h0d3` FOREIGN KEY (`role_id`) REFERENCES `role` (`idRole`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `users` (
  `emailVerified` tinyint(1) NOT NULL DEFAULT '1',
  `authVersion` bigint NOT NULL DEFAULT '0',
  `id` bigint NOT NULL AUTO_INCREMENT,
  `version` bigint DEFAULT NULL,
  `phone` varchar(20) DEFAULT NULL,
  `firstName` varchar(25) NOT NULL,
  `lastName` varchar(25) NOT NULL,
  `email` varchar(255) NOT NULL,
  `password` varchar(255) NOT NULL,
  `status` enum('PENDING_VERIFICATION','ACTIVE','DEACTIVATED','BLOCKED') NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK_6dotkott2kjsp8vw4d0m25fb7` (`email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
/*!40101 SET character_set_client = @saved_cs_client */;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;


-- Constraints and indexes from the previous development scripts.
ALTER TABLE products
    ADD CONSTRAINT fk_products_category_name
    FOREIGN KEY (category) REFERENCES product_categories (name);

CREATE INDEX idx_refund_payment_history ON payment_refunds (payment_id, requestedAt);
