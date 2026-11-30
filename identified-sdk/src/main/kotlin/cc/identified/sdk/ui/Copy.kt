package cc.identified.sdk.ui

import android.content.Context
import cc.identified.sdk.R
import cc.identified.sdk.core.ConsentVersion
import cc.identified.sdk.core.HostedSession
import cc.identified.sdk.core.IDDetailsInput
import java.util.Locale

internal fun flowLanguageLabel(tag: String): String = when (tag) {
    "en" -> "English"
    "fr" -> "Français"
    else -> Locale.forLanguageTag(tag).let { it.getDisplayName(it).ifEmpty { tag } }
}

internal class Copy(private val context: Context, private val selectedLocale: String? = null) {
    val language: String get() = context.getString(R.string.identified_copy_language)
    val locale: Locale get() = context.resources.configuration.locales[0]
    val messageLocale: String get() = selectedLocale ?: language

    fun templateMessage(session: HostedSession?, field: (HostedSession.FlowTemplate.Copy) -> String?): String? {
        val business = session?.branding?.displayName?.takeIf { it.isNotEmpty() } ?: text("entry.brand_fallback")
        return session?.flowTemplate?.message(messageLocale, business, field)
    }

    val consentVersion: String get() = ConsentVersion.localized(language)

    fun idType(key: String): String =
        when (key) {
            "national_id", "passport", "drivers_license", "state_id", "permanent_resident_card", "work_permit" ->
                text("id.option.$key")
            else -> IDDetailsInput.label(key)
        }

    /** The line under an ID type on "Provide an ID". */
    fun idTypeDetail(key: String): String =
        when (key) {
            "national_id", "passport", "drivers_license", "state_id", "permanent_resident_card", "work_permit" ->
                text("id.option.$key.detail")
            else -> ""
        }

    fun proofType(key: String, label: String, hint: String?): Pair<String, String?> =
        if (language == "fr" && key in proofTypes) {
            text("poa.type.$key") to text("poa.type.$key.hint")
        } else {
            label to hint
        }

    private companion object {
        val proofTypes = setOf("utility_bill", "bank_statement", "tenancy_agreement", "tax_document", "government_letter")
    }

    fun text(key: String, vararg args: Any): String {
        val id =
            when (key) {
                "flow.step" -> R.string.identified_flow_step
                "status.no_case" -> R.string.identified_status_no_case
                "doc.government_id" -> R.string.identified_doc_government_id
                "doc.license_front" -> R.string.identified_doc_license_front
                "doc.license_back" -> R.string.identified_doc_license_back
                "doc.selfie" -> R.string.identified_doc_selfie
                "doc.proof_of_address" -> R.string.identified_doc_proof_of_address
                "flow.close" -> R.string.identified_flow_close
                "entry.checking" -> R.string.identified_entry_checking
                "entry.unavailable.title" -> R.string.identified_entry_unavailable_title
                "entry.unavailable.body" -> R.string.identified_entry_unavailable_body
                "entry.unavailable.retry" -> R.string.identified_entry_unavailable_retry
                "entry.title" -> R.string.identified_entry_title
                "entry.language" -> R.string.identified_entry_language
                "entry.body" -> R.string.identified_entry_body
                "entry.brand_fallback" -> R.string.identified_entry_brand_fallback
                "entry.small_print" -> R.string.identified_entry_small_print
                "entry.duration_long" -> R.string.identified_entry_duration_long
                "entry.duration_short" -> R.string.identified_entry_duration_short
                "entry.begin" -> R.string.identified_entry_begin
                "entry.continue" -> R.string.identified_entry_continue
                "consent.title" -> R.string.identified_consent_title
                "consent.subtitle" -> R.string.identified_consent_subtitle
                "consent.brand_fallback" -> R.string.identified_consent_brand_fallback
                "consent.learn_more" -> R.string.identified_consent_learn_more
                "consent.show_less" -> R.string.identified_consent_show_less
                "consent.collect.title" -> R.string.identified_consent_collect_title
                "consent.collect.liveness" -> R.string.identified_consent_collect_liveness
                "consent.collect.tail" -> R.string.identified_consent_collect_tail
                "consent.collect.none" -> R.string.identified_consent_collect_none
                "consent.collect.more1" -> R.string.identified_consent_collect_more1
                "consent.collect.more2" -> R.string.identified_consent_collect_more2
                "consent.collect.more3" -> R.string.identified_consent_collect_more3
                "consent.biometric.title" -> R.string.identified_consent_biometric_title
                "consent.biometric.body" -> R.string.identified_consent_biometric_body
                "consent.biometric.more1" -> R.string.identified_consent_biometric_more1
                "consent.biometric.more2" -> R.string.identified_consent_biometric_more2
                "consent.biometric.more3" -> R.string.identified_consent_biometric_more3
                "consent.background.title" -> R.string.identified_consent_background_title
                "consent.background.body" -> R.string.identified_consent_background_body
                "consent.background.more1" -> R.string.identified_consent_background_more1
                "consent.background.more2" -> R.string.identified_consent_background_more2
                "consent.background.more3" -> R.string.identified_consent_background_more3
                "consent.background.more4" -> R.string.identified_consent_background_more4
                "consent.background.more5" -> R.string.identified_consent_background_more5
                "consent.review.title" -> R.string.identified_consent_review_title
                "consent.review.body" -> R.string.identified_consent_review_body
                "consent.review.more1" -> R.string.identified_consent_review_more1
                "consent.review.more2" -> R.string.identified_consent_review_more2
                "consent.review.more3" -> R.string.identified_consent_review_more3
                "consent.review.more4" -> R.string.identified_consent_review_more4
                "consent.use.title" -> R.string.identified_consent_use_title
                "consent.use.body" -> R.string.identified_consent_use_body
                "consent.use.and_background" -> R.string.identified_consent_use_and_background
                "consent.use.more1" -> R.string.identified_consent_use_more1
                "consent.use.more2" -> R.string.identified_consent_use_more2
                "consent.use.more3" -> R.string.identified_consent_use_more3
                "consent.protection.title" -> R.string.identified_consent_protection_title
                "consent.protection.body" -> R.string.identified_consent_protection_body
                "consent.protection.more1" -> R.string.identified_consent_protection_more1
                "consent.protection.more2" -> R.string.identified_consent_protection_more2
                "consent.protection.more3" -> R.string.identified_consent_protection_more3
                "consent.protection.more4" -> R.string.identified_consent_protection_more4
                "consent.retention.title" -> R.string.identified_consent_retention_title
                "consent.retention.body" -> R.string.identified_consent_retention_body
                "consent.retention.more1" -> R.string.identified_consent_retention_more1
                "consent.retention.more2" -> R.string.identified_consent_retention_more2
                "consent.rights.title" -> R.string.identified_consent_rights_title
                "consent.rights.body" -> R.string.identified_consent_rights_body
                "consent.rights.more1" -> R.string.identified_consent_rights_more1
                "consent.rights.more2" -> R.string.identified_consent_rights_more2
                "consent.rights.more3" -> R.string.identified_consent_rights_more3
                "consent.data.identity" -> R.string.identified_consent_data_identity
                "consent.data.biometric" -> R.string.identified_consent_data_biometric
                "consent.data.background" -> R.string.identified_consent_data_background
                "consent.data.one" -> R.string.identified_consent_data_one
                "consent.data.many" -> R.string.identified_consent_data_many
                "consent.agree.prefix" -> R.string.identified_consent_agree_prefix
                "consent.agree.terms" -> R.string.identified_consent_agree_terms
                "consent.agree.suffix" -> R.string.identified_consent_agree_suffix
                "consent.agree.checkbox" -> R.string.identified_consent_agree_checkbox
                "consent.button" -> R.string.identified_consent_button
                "consent.button_busy" -> R.string.identified_consent_button_busy
                "consent.error" -> R.string.identified_consent_error
                "terms.title" -> R.string.identified_terms_title
                "terms.brand_fallback" -> R.string.identified_terms_brand_fallback
                "terms.1.title" -> R.string.identified_terms_1_title
                "terms.1.p1" -> R.string.identified_terms_1_p1
                "terms.1.p2" -> R.string.identified_terms_1_p2
                "terms.1.p3" -> R.string.identified_terms_1_p3
                "terms.2.title" -> R.string.identified_terms_2_title
                "terms.2.p1" -> R.string.identified_terms_2_p1
                "terms.2.p2" -> R.string.identified_terms_2_p2
                "terms.2.p3" -> R.string.identified_terms_2_p3
                "terms.3.title" -> R.string.identified_terms_3_title
                "terms.3.p1" -> R.string.identified_terms_3_p1
                "terms.3.p2" -> R.string.identified_terms_3_p2
                "terms.3.p3" -> R.string.identified_terms_3_p3
                "terms.4.title" -> R.string.identified_terms_4_title
                "terms.4.p1" -> R.string.identified_terms_4_p1
                "terms.4.p2" -> R.string.identified_terms_4_p2
                "terms.4.p3" -> R.string.identified_terms_4_p3
                "terms.5.title" -> R.string.identified_terms_5_title
                "terms.5.p1" -> R.string.identified_terms_5_p1
                "terms.5.p2" -> R.string.identified_terms_5_p2
                "terms.5.p3" -> R.string.identified_terms_5_p3
                "terms.6.title" -> R.string.identified_terms_6_title
                "terms.6.p1" -> R.string.identified_terms_6_p1
                "terms.6.p2" -> R.string.identified_terms_6_p2
                "terms.7.title" -> R.string.identified_terms_7_title
                "terms.7.p1" -> R.string.identified_terms_7_p1
                "terms.7.p2" -> R.string.identified_terms_7_p2
                "terms.7.p3" -> R.string.identified_terms_7_p3
                "terms.7.p4" -> R.string.identified_terms_7_p4
                "flow.done" -> R.string.identified_flow_done
                "name.title" -> R.string.identified_name_title
                "name.subtitle" -> R.string.identified_name_subtitle
                "name.previous" -> R.string.identified_name_previous
                "name.first" -> R.string.identified_name_first
                "name.middle" -> R.string.identified_name_middle
                "name.last" -> R.string.identified_name_last
                "name.missing" -> R.string.identified_name_missing
                "name.too_long" -> R.string.identified_name_too_long
                "name.error" -> R.string.identified_name_error
                "flow.continue" -> R.string.identified_flow_continue
                "flow.saving" -> R.string.identified_flow_saving
                "id.title" -> R.string.identified_id_title
                "id.passport_issuer" -> R.string.identified_id_passport_issuer
                "id.passport_issuer_other" -> R.string.identified_id_passport_issuer_other
                "id.passport_issuer_required" -> R.string.identified_id_passport_issuer_required
                "id.unavailable" -> R.string.identified_id_unavailable
                "id.subtitle" -> R.string.identified_id_subtitle
                "id.dob" -> R.string.identified_id_dob
                "id.type" -> R.string.identified_id_type
                "id.number" -> R.string.identified_id_number
                "id.missing_dob" -> R.string.identified_id_missing_dob
                "id.missing_type" -> R.string.identified_id_missing_type
                "id.invalid_ghana" -> R.string.identified_id_invalid_ghana
                "id.error" -> R.string.identified_id_error
                "checklist.title" -> R.string.identified_checklist_title
                "checklist.subtitle" -> R.string.identified_checklist_subtitle
                "checklist.loading" -> R.string.identified_checklist_loading
                "checklist.error" -> R.string.identified_checklist_error
                "checklist.retry" -> R.string.identified_checklist_retry
                "checklist.camera.front" -> R.string.identified_checklist_camera_front
                "checklist.camera.back" -> R.string.identified_checklist_camera_back
                "checklist.camera.id" -> R.string.identified_checklist_camera_id
                "checklist.done" -> R.string.identified_checklist_done
                "checklist.required" -> R.string.identified_checklist_required
                "checklist.changes.title" -> R.string.identified_checklist_changes_title
                "checklist.changes.body" -> R.string.identified_checklist_changes_body
                "checklist.changes.name" -> R.string.identified_checklist_changes_name
                "checklist.changes.details" -> R.string.identified_checklist_changes_details
                "checklist.replace" -> R.string.identified_checklist_replace
                "camera.back" -> R.string.identified_camera_back
                "camera.starting" -> R.string.identified_camera_starting
                "camera.capture" -> R.string.identified_camera_capture
                "camera.retake" -> R.string.identified_camera_retake
                "camera.use" -> R.string.identified_camera_use
                "camera.preview" -> R.string.identified_camera_preview
                "camera.denied.title" -> R.string.identified_camera_denied_title
                "camera.denied.body" -> R.string.identified_camera_denied_body
                "camera.denied.settings" -> R.string.identified_camera_denied_settings
                "camera.failed.title" -> R.string.identified_camera_failed_title
                "camera.failed.body" -> R.string.identified_camera_failed_body
                "camera.retry" -> R.string.identified_camera_retry
                "brief.card.point1" -> R.string.identified_brief_card_point1
                "brief.card.point2" -> R.string.identified_brief_card_point2
                "brief.card.point3" -> R.string.identified_brief_card_point3
                "brief.license_front.lead" -> R.string.identified_brief_license_front_lead
                "brief.license_back.lead" -> R.string.identified_brief_license_back_lead
                "brief.license_back.point1" -> R.string.identified_brief_license_back_point1
                "brief.license_back.point2" -> R.string.identified_brief_license_back_point2
                "brief.license_back.point3" -> R.string.identified_brief_license_back_point3
                "brief.government_id.lead" -> R.string.identified_brief_government_id_lead
                "brief.take_id_photo" -> R.string.identified_brief_take_id_photo
                "brief.start_selfie" -> R.string.identified_brief_start_selfie
                "camera.use_and_take_back" -> R.string.identified_camera_use_and_take_back
                "documents.uploading" -> R.string.identified_documents_uploading
                "documents.preparing" -> R.string.identified_documents_preparing
                "documents.choose_photo" -> R.string.identified_documents_choose_photo
                "documents.choose_another" -> R.string.identified_documents_choose_another
                "documents.file_unavailable" -> R.string.identified_documents_file_unavailable
                "documents.invalid_photo" -> R.string.identified_documents_invalid_photo
                "documents.no_camera_upload" -> R.string.identified_documents_no_camera_upload
                "documents.error" -> R.string.identified_documents_error
                "card.hint.fit_edges" -> R.string.identified_card_hint_fit_edges
                "card.hint.light" -> R.string.identified_card_hint_light
                "card.hint.glare" -> R.string.identified_card_hint_glare
                "card.hint.closer" -> R.string.identified_card_hint_closer
                "card.hint.capturing" -> R.string.identified_card_hint_capturing
                "selfie.title" -> R.string.identified_selfie_title
                "selfie.too_few" -> R.string.identified_selfie_too_few
                "selfie.review.text" -> R.string.identified_selfie_review_text
                "selfie.review.alt" -> R.string.identified_selfie_review_alt
                "selfie.processing.scanning" -> R.string.identified_selfie_processing_scanning
                "selfie.processing.matching" -> R.string.identified_selfie_processing_matching
                "selfie.processing.detail" -> R.string.identified_selfie_processing_detail
                "selfie.error" -> R.string.identified_selfie_error
                "selfie.hint.preparing" -> R.string.identified_selfie_hint_preparing
                "selfie.hint.done" -> R.string.identified_selfie_hint_done
                "selfie.hint.center" -> R.string.identified_selfie_hint_center
                "selfie.hint.closer" -> R.string.identified_selfie_hint_closer
                "selfie.hint.back" -> R.string.identified_selfie_hint_back
                "selfie.hint.straight" -> R.string.identified_selfie_hint_straight
                "selfie.hint.hold_photo" -> R.string.identified_selfie_hint_hold_photo
                "selfie.hint.perfect" -> R.string.identified_selfie_hint_perfect
                "selfie.hint.keep_left" -> R.string.identified_selfie_hint_keep_left
                "selfie.hint.keep_right" -> R.string.identified_selfie_hint_keep_right
                "selfie.hint.turn_left" -> R.string.identified_selfie_hint_turn_left
                "selfie.hint.centre" -> R.string.identified_selfie_hint_centre
                "selfie.hint.turn_right" -> R.string.identified_selfie_hint_turn_right
                "selfie.low_light" -> R.string.identified_selfie_low_light
                "selfie.too_far" -> R.string.identified_selfie_too_far
                "selfie.too_close" -> R.string.identified_selfie_too_close
                "selfie.countdown" -> R.string.identified_selfie_countdown
                "selfie.pose.front" -> R.string.identified_selfie_pose_front
                "selfie.pose.left" -> R.string.identified_selfie_pose_left
                "selfie.pose.right" -> R.string.identified_selfie_pose_right
                "selfie.shutter" -> R.string.identified_selfie_shutter
                "selfie.timed.ready" -> R.string.identified_selfie_timed_ready
                "selfie.timed.left" -> R.string.identified_selfie_timed_left
                "selfie.timed.center" -> R.string.identified_selfie_timed_center
                "selfie.timed.right" -> R.string.identified_selfie_timed_right
                "selfie.timed.start" -> R.string.identified_selfie_timed_start
                "poa.address.prompt" -> R.string.identified_poa_address_prompt
                "poa.address.label" -> R.string.identified_poa_address_label
                "poa.address.helper" -> R.string.identified_poa_address_helper
                "poa.address.find" -> R.string.identified_poa_address_find
                "poa.address.checking" -> R.string.identified_poa_address_checking
                "poa.address.unknown" -> R.string.identified_poa_address_unknown
                "poa.address.location" -> R.string.identified_poa_address_location
                "poa.address.location_label" -> R.string.identified_poa_address_location_label
                "poa.address.footnote" -> R.string.identified_poa_address_footnote
                "poa.address.confirm" -> R.string.identified_poa_address_confirm
                "poa.address.no_locality" -> R.string.identified_poa_address_no_locality
                "poa.address.change_it" -> R.string.identified_poa_address_change_it
                "poa.address.right" -> R.string.identified_poa_address_right
                "poa.address.unchecked" -> R.string.identified_poa_address_unchecked
                "poa.address.no_code" -> R.string.identified_poa_address_no_code
                "poa.address.lookup_failed" -> R.string.identified_poa_address_lookup_failed
                "poa.address.not_found" -> R.string.identified_poa_address_not_found
                "poa.location.unavailable" -> R.string.identified_poa_location_unavailable
                "poa.location.denied" -> R.string.identified_poa_location_denied
                "poa.location.timeout" -> R.string.identified_poa_location_timeout
                "poa.location.failed" -> R.string.identified_poa_location_failed
                "poa.requirements.title" -> R.string.identified_poa_requirements_title
                "poa.requirements.type" -> R.string.identified_poa_requirements_type
                "poa.requirements.age" -> R.string.identified_poa_requirements_age
                "poa.requirements.formats" -> R.string.identified_poa_requirements_formats
                "poa.format.photo" -> R.string.identified_poa_format_photo
                "poa.format.pdf" -> R.string.identified_poa_format_pdf
                "poa.format.any" -> R.string.identified_poa_format_any
                "poa.format.or" -> R.string.identified_poa_format_or
                "poa.your_address" -> R.string.identified_poa_your_address
                "poa.change" -> R.string.identified_poa_change
                "poa.pages.one" -> R.string.identified_poa_pages_one
                "poa.pages.many" -> R.string.identified_poa_pages_many
                "poa.pages.more" -> R.string.identified_poa_pages_more
                "poa.pages.max" -> R.string.identified_poa_pages_max
                "poa.refused" -> R.string.identified_poa_refused
                "poa.too_large" -> R.string.identified_poa_too_large
                "poa.unreadable" -> R.string.identified_poa_unreadable
                "poa.prepare_failed" -> R.string.identified_poa_prepare_failed
                "poa.choose_file" -> R.string.identified_poa_choose_file
                "poa.source.files" -> R.string.identified_poa_source_files
                "poa.source.photos" -> R.string.identified_poa_source_photos
                "poa.take_photo" -> R.string.identified_poa_take_photo
                "poa.add_page" -> R.string.identified_poa_add_page
                "poa.hint.dark" -> R.string.identified_poa_hint_dark
                "poa.hint.glare" -> R.string.identified_poa_hint_glare
                "poa.hint.bright" -> R.string.identified_poa_hint_bright
                "poa.hint.blurry" -> R.string.identified_poa_hint_blurry
                "poa.hint.sharp" -> R.string.identified_poa_hint_sharp
                "poa.subtitle" -> R.string.identified_poa_subtitle
                "review.title" -> R.string.identified_review_title
                "review.subtitle" -> R.string.identified_review_subtitle
                "review.loading" -> R.string.identified_review_loading
                "review.load_error" -> R.string.identified_review_load_error
                "review.captured" -> R.string.identified_review_captured
                "review.missing" -> R.string.identified_review_missing
                "review.email.opt_in" -> R.string.identified_review_email_opt_in
                "review.email.detail" -> R.string.identified_review_email_detail
                "review.email.label" -> R.string.identified_review_email_label
                "review.email.placeholder" -> R.string.identified_review_email_placeholder
                "review.email.note" -> R.string.identified_review_email_note
                "review.email.invalid" -> R.string.identified_review_email_invalid
                "review.submit" -> R.string.identified_review_submit
                "review.error" -> R.string.identified_review_error
                "review.processing.scanning" -> R.string.identified_review_processing_scanning
                "review.processing.checking" -> R.string.identified_review_processing_checking
                "review.processing.running" -> R.string.identified_review_processing_running
                "review.processing.almost" -> R.string.identified_review_processing_almost
                "review.processing.detail" -> R.string.identified_review_processing_detail
                "status.loading" -> R.string.identified_status_loading
                "status.fully_verified.title" -> R.string.identified_status_fully_verified_title
                "status.fully_verified.body" -> R.string.identified_status_fully_verified_body
                "status.verified.title" -> R.string.identified_status_verified_title
                "status.verified.body" -> R.string.identified_status_verified_body
                "status.not_approved.title" -> R.string.identified_status_not_approved_title
                "status.not_approved.body" -> R.string.identified_status_not_approved_body
                "status.closed.title" -> R.string.identified_status_closed_title
                "status.closed.body" -> R.string.identified_status_closed_body
                "status.automated.title" -> R.string.identified_status_automated_title
                "status.automated.body" -> R.string.identified_status_automated_body
                "status.manual.title" -> R.string.identified_status_manual_title
                "status.manual.body" -> R.string.identified_status_manual_body
                "status.background_pending.title" ->
                    R.string.identified_status_background_pending_title
                "status.background_pending.body" ->
                    R.string.identified_status_background_pending_body
                "status.in_review.title" -> R.string.identified_status_in_review_title
                "status.in_review.body" -> R.string.identified_status_in_review_body
                "status.submitted.title" -> R.string.identified_status_submitted_title
                "status.submitted.body" -> R.string.identified_status_submitted_body
                "status.changes.title" -> R.string.identified_status_changes_title
                "status.changes.body" -> R.string.identified_status_changes_body
                "status.background.title" -> R.string.identified_status_background_title
                "status.background.body" -> R.string.identified_status_background_body
                "status.pending.title" -> R.string.identified_status_pending_title
                "status.pending.body" -> R.string.identified_status_pending_body
                "status.identity.title" -> R.string.identified_status_identity_title
                "status.identity.done" -> R.string.identified_status_identity_done
                "status.identity.review" -> R.string.identified_status_identity_review
                "status.identity.running" -> R.string.identified_status_identity_running
                "status.badge.verified" -> R.string.identified_status_badge_verified
                "status.badge.needs_review" -> R.string.identified_status_badge_needs_review
                "status.badge.in_progress" -> R.string.identified_status_badge_in_progress
                "status.badge.live" -> R.string.identified_status_badge_live
                "status.auto.title" -> R.string.identified_status_auto_title
                "status.auto.updates" -> R.string.identified_status_auto_updates
                "status.auto.note" -> R.string.identified_status_auto_note
                "status.screening.one" -> R.string.identified_status_screening_one
                "status.screening.many" -> R.string.identified_status_screening_many
                "status.screening.none" -> R.string.identified_status_screening_none
                "status.screening.note" -> R.string.identified_status_screening_note
                "status.note" -> R.string.identified_status_note
                "status.reason.eyebrow" -> R.string.identified_status_reason_eyebrow
                "status.reason.mismatch.title" -> R.string.identified_status_reason_mismatch_title
                "status.reason.mismatch.message" ->
                    R.string.identified_status_reason_mismatch_message
                "status.reason.selected" -> R.string.identified_status_reason_selected
                "status.reason.detected" -> R.string.identified_status_reason_detected
                "status.reason.name.title" -> R.string.identified_status_reason_name_title
                "status.reason.name.message" -> R.string.identified_status_reason_name_message
                "status.reason.number.title" -> R.string.identified_status_reason_number_title
                "status.reason.number.message" -> R.string.identified_status_reason_number_message
                "status.case_id" -> R.string.identified_status_case_id
                "status.current" -> R.string.identified_status_current
                "status.resubmit" -> R.string.identified_status_resubmit
                "captured.title" -> R.string.identified_captured_title
                "captured.pdf" -> R.string.identified_captured_pdf
                "consent.phone.title" -> R.string.identified_consent_phone_title
                "consent.phone.body" -> R.string.identified_consent_phone_body
                "consent.phone.more" -> R.string.identified_consent_phone_more
                "contact.email.title" -> R.string.identified_contact_email_title
                "contact.email.subtitle" -> R.string.identified_contact_email_subtitle
                "contact.email.instructions" -> R.string.identified_contact_email_instructions
                "contact.email.field" -> R.string.identified_contact_email_field
                "contact.email.verify" -> R.string.identified_contact_email_verify
                "contact.email.verified" -> R.string.identified_contact_email_verified
                "contact.email.required" -> R.string.identified_contact_email_required
                "contact.email.invalid" -> R.string.identified_contact_email_invalid
                "contact.phone.title" -> R.string.identified_contact_phone_title
                "contact.phone.subtitle" -> R.string.identified_contact_phone_subtitle
                "contact.phone.instructions" -> R.string.identified_contact_phone_instructions
                "contact.phone.field" -> R.string.identified_contact_phone_field
                "contact.phone.verify" -> R.string.identified_contact_phone_verify
                "contact.phone.verified" -> R.string.identified_contact_phone_verified
                "contact.phone.required" -> R.string.identified_contact_phone_required
                "contact.phone.invalid" -> R.string.identified_contact_phone_invalid
                "contact.code" -> R.string.identified_contact_code
                "contact.send" -> R.string.identified_contact_send
                "contact.resend" -> R.string.identified_contact_resend
                "contact.expired" -> R.string.identified_contact_expired
                "contact.expiry" -> R.string.identified_contact_expiry
                "contact.resend_at" -> R.string.identified_contact_resend_at
                "contact.load_failed" -> R.string.identified_contact_load_failed
                "contact.send_failed" -> R.string.identified_contact_send_failed
                "contact.verify_failed" -> R.string.identified_contact_verify_failed
                "contact.rate_limited" -> R.string.identified_contact_rate_limited
                "contact.invalid_code" -> R.string.identified_contact_invalid_code
                "consent.contact.title" -> R.string.identified_consent_contact_title
                "consent.contact.body" -> R.string.identified_consent_contact_body
                "consent.contact.more" -> R.string.identified_consent_contact_more
                "consent.use.more4" -> R.string.identified_consent_use_more4
                "consent.retention.more3" -> R.string.identified_consent_retention_more3
                "consent.rights.more4" -> R.string.identified_consent_rights_more4
                "terms.5.p4" -> R.string.identified_terms_5_p4
                "id.option.national_id" -> R.string.identified_id_option_national_id
                "id.option.passport" -> R.string.identified_id_option_passport
                "id.option.drivers_license" -> R.string.identified_id_option_drivers_license
                "id.option.state_id" -> R.string.identified_id_option_state_id
                "id.option.permanent_resident_card" -> R.string.identified_id_option_permanent_resident_card
                "id.option.work_permit" -> R.string.identified_id_option_work_permit
                "poa.type.utility_bill" -> R.string.identified_poa_type_utility_bill
                "poa.type.utility_bill.hint" -> R.string.identified_poa_type_utility_bill_hint
                "poa.type.bank_statement" -> R.string.identified_poa_type_bank_statement
                "poa.type.bank_statement.hint" -> R.string.identified_poa_type_bank_statement_hint
                "poa.type.tenancy_agreement" -> R.string.identified_poa_type_tenancy_agreement
                "poa.type.tenancy_agreement.hint" -> R.string.identified_poa_type_tenancy_agreement_hint
                "poa.type.tax_document" -> R.string.identified_poa_type_tax_document
                "poa.type.tax_document.hint" -> R.string.identified_poa_type_tax_document_hint
                "poa.type.government_letter" -> R.string.identified_poa_type_government_letter
                "poa.type.government_letter.hint" -> R.string.identified_poa_type_government_letter_hint
                "installation.opt_in" -> R.string.identified_installation_opt_in
                "installation.explainer" -> R.string.identified_installation_explainer
                "installation.remove" -> R.string.identified_installation_remove
                "installation.removed" -> R.string.identified_installation_removed
                "installation.remove_failed" -> R.string.identified_installation_remove_failed
                "monitoring.allow" -> R.string.identified_monitoring_allow
                "monitoring.explainer" -> R.string.identified_monitoring_explainer
                "monitoring.withdraw" -> R.string.identified_monitoring_withdraw
                "monitoring.withdrawn" -> R.string.identified_monitoring_withdrawn
                "monitoring.withdraw_failed" -> R.string.identified_monitoring_withdraw_failed
                "monitoring.unconfirmed" -> R.string.identified_monitoring_unconfirmed
                "entry.need.id" -> R.string.identified_entry_need_id
                "entry.need.id_detail" -> R.string.identified_entry_need_id_detail
                "entry.need.selfie" -> R.string.identified_entry_need_selfie
                "entry.need.selfie_detail" -> R.string.identified_entry_need_selfie_detail
                "entry.need.address" -> R.string.identified_entry_need_address
                "entry.need.address_detail" -> R.string.identified_entry_need_address_detail
                "entry.on_behalf" -> R.string.identified_entry_on_behalf
                "id.choose.title" -> R.string.identified_id_choose_title
                "id.choose.subtitle" -> R.string.identified_id_choose_subtitle
                "id.country" -> R.string.identified_id_country
                "id.country.search" -> R.string.identified_id_country_search
                "id.country.none" -> R.string.identified_id_country_none
                "id.recommended" -> R.string.identified_id_recommended
                "id.invalid_number" -> R.string.identified_id_invalid_number
                "id.option.national_id.detail" -> R.string.identified_id_option_national_id_detail
                "id.option.passport.detail" -> R.string.identified_id_option_passport_detail
                "id.option.drivers_license.detail" -> R.string.identified_id_option_drivers_license_detail
                "id.option.state_id.detail" -> R.string.identified_id_option_state_id_detail
                "id.option.permanent_resident_card.detail" -> R.string.identified_id_option_permanent_resident_card_detail
                "id.option.work_permit.detail" -> R.string.identified_id_option_work_permit_detail
                "capture.title.front" -> R.string.identified_capture_title_front
                "capture.title.back" -> R.string.identified_capture_title_back
                "capture.upload_instead" -> R.string.identified_capture_upload_instead
                "confirm.title" -> R.string.identified_confirm_title
                "confirm.body" -> R.string.identified_confirm_body
                "confirm.body_back" -> R.string.identified_confirm_body_back
                "camera.retake_photo" -> R.string.identified_camera_retake_photo
                "documents.uploading_detail" -> R.string.identified_documents_uploading_detail
                "selfie.lede" -> R.string.identified_selfie_lede
                "selfie.tip.light" -> R.string.identified_selfie_tip_light
                "selfie.tip.glasses" -> R.string.identified_selfie_tip_glasses
                else -> error("Unknown copy key: $key")
            }
        return if (args.isEmpty()) context.getString(id) else context.getString(id, *args)
    }
}
