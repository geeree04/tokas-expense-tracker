package io.github.geeree04.tokas

import android.content.Context
import android.content.Intent
import android.content.IntentSender
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import io.github.geeree04.tokas.screens.backup.CloudAccount
import io.github.geeree04.tokas.sync.DriveCloud
import io.github.geeree04.tokas.sync.SyncException
import io.github.geeree04.tokas.sync.SyncException.Reason
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * The Google account of the phone. Google Play services shows the page and keeps the permission,
 * so ToKas holds no password and no lasting key. Google knows the app by its name and signature.
 */
class AndroidGoogle(context: Context) : CloudAccount, DriveCloud.Access {

    private val client = Identity.getAuthorizationClient(context)
    private var done: ((Reason?) -> Unit)? = null

    /** Opens Google's page. Only there while the app is on the screen. */
    var show: ((IntentSender) -> Unit)? = null

    override val cloud = DriveCloud(this)

    override fun signIn(done: (Reason?) -> Unit) {
        this.done = done
        client.authorize(request { setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT) })
            .addOnSuccessListener { result ->
                val page = result.pendingIntent
                val show = show
                when {
                    !result.hasResolution() || page == null -> finish(result.problem())
                    show == null -> finish(Reason.SIGN_IN)
                    else -> show(page.intentSender)
                }
            }
            .addOnFailureListener { finish(reason(it)) }
    }

    /** The person has answered on Google's page. */
    fun answered(answer: Intent?) = finish(
        try {
            client.getAuthorizationResultFromIntent(answer).problem()
        } catch (e: ApiException) {
            reason(e)
        },
    )

    override fun stopWaiting() {
        done = null
    }

    /** ToKas simply stops asking. Taking the permission back would sign out the laptop too. */
    override fun signOut() = Unit

    override fun token(): String = wait(client.authorize(request())).let { result ->
        result.accessToken?.takeIf { !result.hasResolution() }
            ?: throw SyncException(Reason.SIGN_IN, "The permission is not there any more", null)
    }

    override fun ended(token: String) {
        wait(client.clearToken(ClearTokenRequest.builder().setToken(token).build()))
    }

    private fun finish(problem: Reason?) {
        done?.invoke(problem)
        done = null
    }

    /** On Google's page the permission can be left out. */
    private fun AuthorizationResult.problem(): Reason? =
        if (DriveCloud.SCOPE in grantedScopes) null else Reason.SIGN_IN

    private fun request(more: AuthorizationRequest.Builder.() -> Unit = {}) =
        AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DriveCloud.SCOPE)))
            .apply(more)
            .build()

    private fun <T> wait(task: Task<T>): T = try {
        Tasks.await(task, PATIENCE, TimeUnit.SECONDS)
    } catch (e: ExecutionException) {
        throw SyncException(reason(e.cause), "Google Play services refused", e)
    } catch (e: TimeoutException) {
        throw SyncException(Reason.OFFLINE, "Google Play services did not answer", e)
    }

    private fun reason(problem: Throwable?): Reason = when ((problem as? ApiException)?.statusCode) {
        CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT -> Reason.OFFLINE
        CommonStatusCodes.CANCELED, CommonStatusCodes.SIGN_IN_REQUIRED,
        CommonStatusCodes.RESOLUTION_REQUIRED,
        -> Reason.SIGN_IN
        else -> Reason.FAILED
    }

    private companion object {
        const val PATIENCE = 30L
    }
}
