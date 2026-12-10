package com.api.crud;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.api.crud.controllers.DigitalDeliveryController;
import com.api.crud.exceptions.InvalidRequestException;
import com.api.crud.services.*;

import org.junit.jupiter.api.Test;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class DigitalDownloadControllerTests {

    @Test
    void failedCompletionIsRetriedWithoutClaimingOrStreamingAgain() throws Exception {
        var deliveries = mock(DigitalDeliveryService.class);
        var completion = mock(DigitalDeliveryCompletionService.class);
        var files = mock(DigitalFileGateway.class);
        var controller = new DigitalDeliveryController(
                deliveries, files, new DigitalDownloadService(deliveries, completion));
        var grant = new DigitalDeliveryService.DownloadGrant(20L, "https://example.com/file.zip", 10L, 11L);
        var auth = new UsernamePasswordAuthenticationToken("buyer@example.com", null);
        var request = new MockHttpServletRequest("GET", "/digital-deliveries/20/download");
        var response = new MockHttpServletResponse();
        when(deliveries.claim("buyer@example.com", 20L, "token")).thenReturn(grant);
        doThrow(new TransientDataAccessResourceException("Base no disponible"))
                .doNothing().when(completion).completeDownload("buyer@example.com", 20L);

        controller.download(auth, 20L, "token", request, response);

        verify(deliveries).claim("buyer@example.com", 20L, "token");
        verify(files).stream(grant, response);
        verify(completion, times(2)).completeDownload("buyer@example.com", 20L);
        verify(deliveries, never()).restoreFailedDownload(anyLong());
    }

    @Test
    void headAndRangeRequestsDoNotConsumeAnAttempt() {
        DigitalDeliveryService deliveries = mock(DigitalDeliveryService.class);
        DigitalFileGateway files = mock(DigitalFileGateway.class);
        DigitalDownloadService downloads = mock(DigitalDownloadService.class);
        DigitalDeliveryController controller = new DigitalDeliveryController(deliveries, files, downloads);
        var auth = new UsernamePasswordAuthenticationToken("buyer@example.com", null);
        MockHttpServletRequest request =
                new MockHttpServletRequest("HEAD", "/digital-deliveries/20/download");
        assertThrows(
                InvalidRequestException.class,
                () ->
                        controller.download(
                                auth, 20L, "token", request, new MockHttpServletResponse()));
        request.setMethod("GET");
        request.addHeader("Range", "bytes=0-10");
        assertThrows(
                InvalidRequestException.class,
                () ->
                        controller.download(
                                auth, 20L, "token", request, new MockHttpServletResponse()));
        verifyNoInteractions(deliveries, files, downloads);
    }

    @Test
    void unconfiguredUntrustedAndNonHttpsSourcesAreBlockedWithoutNetworkAccess() {
        DigitalFileGateway files = new DigitalFileGateway();
        assertThrows(
                com.api.crud.exceptions.ExternalServiceException.class,
                () -> files.validateSource("https://example.com/file.zip"));
        assertThrows(
                com.api.crud.exceptions.ExternalServiceException.class,
                () -> files.validateSource("http://127.0.0.1/file.zip"));
        assertThrows(
                com.api.crud.exceptions.ExternalServiceException.class,
                () -> files.validateSource("file:///etc/passwd"));
    }
}
