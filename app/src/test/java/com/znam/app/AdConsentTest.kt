package com.znam.app

import android.app.Activity
import android.os.Looper
import androidx.activity.ComponentActivity
import com.google.android.ump.ConsentForm
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentInformation.ConsentStatus
import com.google.android.ump.ConsentInformation.PrivacyOptionsRequirementStatus
import com.google.android.ump.FormError
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.mockito.Mockito.mock
import org.mockito.stubbing.Answer
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class AdConsentTest {

    private class Update(
        val success: ConsentInformation.OnConsentInfoUpdateSuccessListener,
        val failure: ConsentInformation.OnConsentInfoUpdateFailureListener
    )

    private var status = ConsentStatus.REQUIRED
    private var canRequest = false
    private var privacy = PrivacyOptionsRequirementStatus.NOT_REQUIRED
    private var updateThrows = false
    private var formThrows = false
    private var changes = 0
    private val updates = ArrayList<Update>()
    private val forms = ArrayList<ConsentForm.OnConsentFormDismissedListener>()
    private val privacyForms = ArrayList<ConsentForm.OnConsentFormDismissedListener>()

    // One answer for the whole mock: no argument matchers on the UMP parameters.
    private val information = mock(ConsentInformation::class.java, Answer<Any?> { call ->
        when (call.method.name) {
            "requestConsentInfoUpdate" -> {
                updates.add(Update(call.getArgument(2), call.getArgument(3)))
                if (updateThrows) throw IllegalStateException("update")
                null
            }
            "getConsentStatus" -> status
            "canRequestAds" -> canRequest
            "getPrivacyOptionsRequirementStatus" -> privacy
            else -> null
        }
    })

    private val consent = AdConsent(
        information,
        { _: Activity, listener ->
            forms.add(listener)
            if (formThrows) throw IllegalStateException("form")
        },
        { _: Activity, listener ->
            privacyForms.add(listener)
            if (formThrows) throw IllegalStateException("privacy options")
        }
    )

    private val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
    private val activity = controller.get()

    @After
    fun tearDown() = stopKoin()

    private fun gather(on: ComponentActivity = activity) {
        consent.gather(on) { changes++ }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun succeed() = updates.last().success.onConsentInfoUpdateSuccess()

    @Test
    fun noFormWhenTheUpdateFails() {
        status = ConsentStatus.UNKNOWN
        gather()
        updates.last().failure.onConsentInfoUpdateFailure(FormError(1, "offline"))
        assertTrue(forms.isEmpty())
        assertEquals(1, updates.size)
        gather()
        assertEquals(2, updates.size)
    }

    @Test
    fun formIsAskedForAfterASuccessfulUpdate() {
        gather()
        succeed()
        assertEquals(1, forms.size)
    }

    @Test
    fun noFormWhenNotResumedAndTheNextResumeTriesAgain() {
        gather()
        controller.pause()
        succeed()
        assertTrue(forms.isEmpty())
        controller.resume()
        gather()
        assertEquals(2, updates.size)
        succeed()
        assertEquals(1, forms.size)
    }

    @Test
    fun oneUpdateWhileTheUpdateOrTheFormIsPending() {
        gather()
        gather()
        assertEquals(1, updates.size)
        succeed()
        gather()
        assertEquals(1, updates.size)
        forms.last().onConsentFormDismissed(FormError(1, "failed"))
        assertEquals(1, updates.size)
        gather()
        assertEquals(2, updates.size)
    }

    @Test
    fun aPendingActivityDoesNotBlockAnother() {
        gather()
        gather(Robolectric.buildActivity(ComponentActivity::class.java).setup().get())
        assertEquals(2, updates.size)
    }

    @Test
    fun noNewUpdateOnceConsentIsObtained() = noNewUpdateAfter(ConsentStatus.OBTAINED)

    @Test
    fun noNewUpdateOnceConsentIsNotRequired() = noNewUpdateAfter(ConsentStatus.NOT_REQUIRED)

    private fun noNewUpdateAfter(answer: Int) {
        status = answer
        gather()
        succeed()
        forms.last().onConsentFormDismissed(null)
        gather()
        assertEquals(1, updates.size)
    }

    @Test
    fun newUpdateWhileConsentIsRequired() {
        gather()
        succeed()
        forms.last().onConsentFormDismissed(null)
        gather()
        assertEquals(2, updates.size)
    }

    @Test
    fun canRequestAdsPassesBothValuesThrough() {
        canRequest = true
        assertTrue(consent.canRequestAds())
        canRequest = false
        assertFalse(consent.canRequestAds())
    }

    @Test
    fun aThrowingUpdateIsSwallowedAndTheNextCallAsksAgain() {
        status = ConsentStatus.UNKNOWN
        updateThrows = true
        gather()
        assertEquals(0, changes)
        updateThrows = false
        gather()
        assertEquals(2, updates.size)
    }

    @Test
    fun aThrowingFormIsSwallowedAndTheNextCallAsksAgain() {
        formThrows = true
        gather()
        succeed()
        assertEquals(1, forms.size)
        assertEquals(1, changes)
        gather()
        assertEquals(2, updates.size)
    }

    @Test
    fun aThrowingPrivacyOptionsFormIsSwallowed() {
        formThrows = true
        consent.showPrivacyOptions(activity) { changes++ }
        assertEquals(1, privacyForms.size)
        assertEquals(0, changes)
    }

    @Test
    fun privacyOptionsRequiredOnlyWhenUmpSaysRequired() {
        privacy = PrivacyOptionsRequirementStatus.REQUIRED
        assertTrue(consent.privacyOptionsRequired())
        privacy = PrivacyOptionsRequirementStatus.NOT_REQUIRED
        assertFalse(consent.privacyOptionsRequired())
        privacy = PrivacyOptionsRequirementStatus.UNKNOWN
        assertFalse(consent.privacyOptionsRequired())
    }

    @Test
    fun onChangedAfterTheUpdateAndAfterEachForm() {
        gather()
        succeed()
        assertEquals(1, changes)
        forms.last().onConsentFormDismissed(null)
        assertEquals(2, changes)
        consent.showPrivacyOptions(activity) { changes++ }
        privacyForms.last().onConsentFormDismissed(null)
        assertEquals(3, changes)
    }

    @Test
    fun noFormWhenTheActivityIsFinishing() {
        gather()
        activity.finish()
        succeed()
        assertTrue(forms.isEmpty())
    }
}
