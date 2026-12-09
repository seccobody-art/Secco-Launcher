package com.secco.launcher.core.accounts

import android.net.Uri
import java.net.URLEncoder

/**
 * Microsoft girişi ayarları.
 *
 * CLIENT_ID boş iken Microsoft girişi kapalıdır. Adım 2'de Azure portalında
 * kayıtlı uygulamanın kimliği buraya yazılacak. O zaman [MicrosoftAuth.buildAuthorizeUrl]
 * gerçek giriş adresini üretir.
 */
object MicrosoftAuthConfig {
    const val CLIENT_ID: String = ""
}

/**
 * Microsoft (Xbox Live) OAuth2 giriş iskeleti.
 *
 * Bu adımda: giriş adresi üretimi ve yönlendirme (redirect) ayrıştırma hazır.
 * Sonraki adımda: kod -> token değişimi, XBL/XSTS zinciri ve Minecraft profili.
 * Hatalı ya da sahte bir oturum üretilmez; istemci kimliği yoksa giriş başlamaz.
 */
object MicrosoftAuth {

    const val AUTHORIZE_ENDPOINT = "https://login.live.com/oauth20_authorize.srf"
    const val REDIRECT_URI = "https://login.live.com/oauth20_desktop.srf"

    private val SCOPES = listOf("service::user.auth.xboxlive.com::MBI_SSL")

    /** İstemci kimliği girildi mi? */
    val isConfigured: Boolean
        get() = MicrosoftAuthConfig.CLIENT_ID.isNotBlank()

    /**
     * Tarayıcıda açılacak giriş adresi. Yapılandırma yoksa null döner.
     * state: CSRF koruması için rastgele metin; yönlendirmede geri gelir.
     */
    fun buildAuthorizeUrl(state: String): String? {
        if (!isConfigured) return null
        val params = listOf(
            "client_id" to MicrosoftAuthConfig.CLIENT_ID,
            "response_type" to "code",
            "redirect_uri" to REDIRECT_URI,
            "scope" to SCOPES.joinToString(" "),
            "prompt" to "select_account",
            "state" to state
        )
        val query = params.joinToString("&") { (key, value) ->
            key + "=" + URLEncoder.encode(value, "UTF-8")
        }
        return AUTHORIZE_ENDPOINT + "?" + query
    }

    /**
     * Giriş sonrası dönen adresi (redirect URI) ayrıştırır.
     * Kod varsa [MicrosoftRedirect.Code], hata varsa [MicrosoftRedirect.Error],
     * ikisi de yoksa null döner.
     */
    fun parseRedirect(redirectUrl: String): MicrosoftRedirect? {
        val uri = Uri.parse(redirectUrl)
        val error = uri.getQueryParameter("error")
        if (error != null) {
            return MicrosoftRedirect.Error(
                error = error,
                description = uri.getQueryParameter("error_description")
            )
        }
        val code = uri.getQueryParameter("code") ?: return null
        return MicrosoftRedirect.Code(
            code = code,
            state = uri.getQueryParameter("state")
        )
    }
}

/** Microsoft giriş yönlendirmesinin sonucu. */
sealed interface MicrosoftRedirect {
    data class Code(val code: String, val state: String?) : MicrosoftRedirect
    data class Error(val error: String, val description: String?) : MicrosoftRedirect
}
