package org.stuvvion.stuvcommerce.invoicing.adapter.output.einvoicing

import java.util.UUID
import kotlinx.coroutines.CancellationException
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientResponseException
import org.springframework.web.reactive.function.client.awaitBody
import org.stuvvion.stuvcommerce.invoicing.application.port.output.InvoicingUnavailable

/** `POST /api/v1/service/organization-tokens` de Management (scope `organization-tokens:issue`). Cada emisión queda en su auditoría. */
class ManagementOrganizationTokens(private val http: WebClient, private val serviceToken: suspend (Boolean) -> String) : OrganizationTokenSource {
    override suspend fun tokenFor(organizationId: UUID): String = try {
        request(organizationId, serviceToken(false))
    } catch (e: WebClientResponseException.Unauthorized) {
        request(organizationId, serviceToken(true))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw InvoicingUnavailable("management_token_unavailable")
    }

    private suspend fun request(organizationId: UUID, token: String): String =
        http.post().uri("/api/v1/service/organization-tokens").headers { it.setBearerAuth(token) }.bodyValue(mapOf("organizationId" to organizationId.toString()))
            .retrieve().awaitBody<Map<String, Any?>>()["access_token"] as? String ?: throw InvoicingUnavailable("management_token_unavailable")
}
