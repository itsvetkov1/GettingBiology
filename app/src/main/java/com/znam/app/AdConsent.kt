package com.znam.app

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import com.google.android.ump.ConsentForm
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.FormError
import com.google.android.ump.UserMessagingPlatform
import java.util.Collections
import java.util.WeakHashMap

/**
 * The consent question for ads: every UMP call of the app is made here. Consent itself is not
 * kept; each answer is read from [ConsentInformation]. One instance per process.
 */
internal class AdConsent(
    private val consentInformation: ConsentInformation,
    private val loadAndShowFormIfRequired: (Activity, ConsentForm.OnConsentFormDismissedListener) -> Unit =
        UserMessagingPlatform::loadAndShowConsentFormIfRequired,
    private val showPrivacyOptionsForm: (Activity, ConsentForm.OnConsentFormDismissedListener) -> Unit =
        UserMessagingPlatform::showPrivacyOptionsForm
) {
    constructor(context: Context) : this(UserMessagingPlatform.getConsentInformation(context))

    private var updated = false

    /** Activities with an update or a form under way. Per activity, so a recreated one can start. */
    private val pending: MutableSet<Activity> = Collections.newSetFromMap(WeakHashMap())

    fun canRequestAds(): Boolean = consentInformation.canRequestAds()

    fun privacyOptionsRequired(): Boolean = consentInformation.privacyOptionsRequirementStatus ==
        ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    /**
     * To be called each time [activity] is resumed. Updates the consent information and shows the
     * form if one is required. [onChanged] is called when the answers above may be different.
     */
    fun gather(activity: ComponentActivity, onChanged: () -> Unit) {
        if (updated && consentInformation.consentStatus != ConsentInformation.ConsentStatus.REQUIRED) return
        if (!pending.add(activity)) return
        val parameters = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(false)
            .build()
        try {
            consentInformation.requestConsentInfoUpdate(
                activity,
                parameters,
                {
                    updated = true
                    report(onChanged)
                    if (activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && !activity.isFinishing) {
                        showFormIfRequired(activity, onChanged)
                    } else {
                        pending.remove(activity)
                    }
                },
                { error ->
                    pending.remove(activity)
                    warn("Consent update failed", error)
                }
            )
        } catch (e: RuntimeException) {
            pending.remove(activity)
            Log.w(TAG, "Consent update failed", e)
        }
    }

    private fun showFormIfRequired(activity: Activity, onChanged: () -> Unit) {
        try {
            loadAndShowFormIfRequired(activity) { error ->
                pending.remove(activity)
                onFormClosed(error, onChanged)
            }
        } catch (e: RuntimeException) {
            pending.remove(activity)
            Log.w(TAG, "Consent form failed", e)
        }
    }

    /** The form in which the user changes an earlier choice. */
    fun showPrivacyOptions(activity: Activity, onChanged: () -> Unit) {
        try {
            showPrivacyOptionsForm(activity) { error -> onFormClosed(error, onChanged) }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Privacy options form failed", e)
        }
    }

    private fun onFormClosed(error: FormError?, onChanged: () -> Unit) {
        if (error != null) warn("Consent form failed", error)
        report(onChanged)
    }

    private fun report(onChanged: () -> Unit) {
        Log.d(
            TAG,
            "status=${consentInformation.consentStatus} canRequestAds=${canRequestAds()} " +
                "privacyOptions=${privacyOptionsRequired()}"
        )
        onChanged()
    }

    private fun warn(what: String, error: FormError) {
        Log.w(TAG, "$what: ${error.errorCode} ${error.message}")
    }

    private companion object {
        const val TAG = "AdConsent"
    }
}
