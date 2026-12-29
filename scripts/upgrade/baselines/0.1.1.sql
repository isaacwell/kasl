--
-- PostgreSQL database dump
--

\restrict LatPIHzDfJPxOkswftZq4E1iSRaUvQYBallm1MrGUBboQf8Nw836ecQdeVtcjTY

-- Dumped from database version 18.7 (Debian 18.7-1.pgdg13+5)
-- Dumped by pg_dump version 18.7 (Debian 18.7-1.pgdg13+5)

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET transaction_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

ALTER TABLE IF EXISTS ONLY site.sample_order DROP CONSTRAINT IF EXISTS sample_order_member_id_fkey;
ALTER TABLE IF EXISTS ONLY site.member_post DROP CONSTRAINT IF EXISTS member_post_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl_retained.hold_snapshot DROP CONSTRAINT IF EXISTS hold_snapshot_hold_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl_retained.hold_snapshot_file DROP CONSTRAINT IF EXISTS hold_snapshot_file_snapshot_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.privacy_training_attendee DROP CONSTRAINT IF EXISTS privacy_training_attendee_training_fk;
ALTER TABLE IF EXISTS ONLY kasl_audit.plan_review_item DROP CONSTRAINT IF EXISTS plan_review_item_review_fk;
ALTER TABLE IF EXISTS ONLY kasl_audit.plan_review_action DROP CONSTRAINT IF EXISTS plan_review_action_item_fk;
ALTER TABLE IF EXISTS ONLY kasl_audit.account_review_item DROP CONSTRAINT IF EXISTS account_review_item_review_fk;
ALTER TABLE IF EXISTS ONLY kasl.work_hours_day DROP CONSTRAINT IF EXISTS work_hours_day_work_hours_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.spring_session_attributes DROP CONSTRAINT IF EXISTS spring_session_attributes_fk;
ALTER TABLE IF EXISTS ONLY kasl.report DROP CONSTRAINT IF EXISTS report_reporter_member_fk;
ALTER TABLE IF EXISTS ONLY kasl.report DROP CONSTRAINT IF EXISTS report_legal_request_fk;
ALTER TABLE IF EXISTS ONLY kasl.report_contact DROP CONSTRAINT IF EXISTS report_contact_report_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_request_withdrawn DROP CONSTRAINT IF EXISTS privacy_request_withdrawn_request_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_request_unlisted_check DROP CONSTRAINT IF EXISTS privacy_request_unlisted_check_request_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_request_subject DROP CONSTRAINT IF EXISTS privacy_request_subject_request_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_request_recipient_check DROP CONSTRAINT IF EXISTS privacy_request_recipient_check_request_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_request DROP CONSTRAINT IF EXISTS privacy_request_hold_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_request_content DROP CONSTRAINT IF EXISTS privacy_request_content_request_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_recipient_revision DROP CONSTRAINT IF EXISTS privacy_recipient_revision_recipient_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_provision_subject DROP CONSTRAINT IF EXISTS privacy_provision_subject_scope_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_provision_scope DROP CONSTRAINT IF EXISTS privacy_provision_scope_provision_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_provision DROP CONSTRAINT IF EXISTS privacy_provision_recipient_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_provision DROP CONSTRAINT IF EXISTS privacy_provision_hold_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_incident_notice DROP CONSTRAINT IF EXISTS privacy_incident_notice_mail_batch_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_incident_notice DROP CONSTRAINT IF EXISTS privacy_incident_notice_incident_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_incident_notice_draft DROP CONSTRAINT IF EXISTS privacy_incident_notice_draft_incident_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_incident_form_recipient DROP CONSTRAINT IF EXISTS privacy_incident_form_recipient_submission_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_incident_form_recipient DROP CONSTRAINT IF EXISTS privacy_incident_form_recipient_notice_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_usage_notice_refusal DROP CONSTRAINT IF EXISTS member_usage_notice_refusal_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_upload DROP CONSTRAINT IF EXISTS member_upload_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_upload DROP CONSTRAINT IF EXISTS member_upload_file_public_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_token DROP CONSTRAINT IF EXISTS member_token_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_terms_history DROP CONSTRAINT IF EXISTS member_terms_history_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_social DROP CONSTRAINT IF EXISTS member_social_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_session DROP CONSTRAINT IF EXISTS member_session_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_scheduled_suspension DROP CONSTRAINT IF EXISTS member_scheduled_suspension_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_reset_notice DROP CONSTRAINT IF EXISTS member_reset_notice_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_passkey_handle DROP CONSTRAINT IF EXISTS member_passkey_handle_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_login_ip DROP CONSTRAINT IF EXISTS member_login_ip_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_keep_login DROP CONSTRAINT IF EXISTS member_keep_login_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_incident_recipient DROP CONSTRAINT IF EXISTS member_incident_recipient_notice_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_incident_recipient DROP CONSTRAINT IF EXISTS member_incident_recipient_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_identity DROP CONSTRAINT IF EXISTS member_identity_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_guardian DROP CONSTRAINT IF EXISTS member_guardian_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_email_code DROP CONSTRAINT IF EXISTS member_email_code_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_credential DROP CONSTRAINT IF EXISTS member_credential_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.member_consent DROP CONSTRAINT IF EXISTS member_consent_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.maintenance_preview_link DROP CONSTRAINT IF EXISTS maintenance_preview_link_round_fkey;
ALTER TABLE IF EXISTS ONLY kasl.mail_outbox DROP CONSTRAINT IF EXISTS mail_outbox_batch_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.legal_request_target DROP CONSTRAINT IF EXISTS legal_request_target_request_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.legal_request_target DROP CONSTRAINT IF EXISTS legal_request_target_report_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.legal_request_target DROP CONSTRAINT IF EXISTS legal_request_target_author_member_fk;
ALTER TABLE IF EXISTS ONLY kasl.legal_request_file DROP CONSTRAINT IF EXISTS legal_request_file_vault_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.legal_request_file DROP CONSTRAINT IF EXISTS legal_request_file_request_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.legal_request_event DROP CONSTRAINT IF EXISTS legal_request_event_request_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.legal_request_contact DROP CONSTRAINT IF EXISTS legal_request_contact_request_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.launch_step_deferral DROP CONSTRAINT IF EXISTS launch_step_deferral_deferred_by_fkey;
ALTER TABLE IF EXISTS ONLY kasl.internal_plan_read DROP CONSTRAINT IF EXISTS internal_plan_read_user_fk;
ALTER TABLE IF EXISTS ONLY kasl.internal_plan_omission DROP CONSTRAINT IF EXISTS internal_plan_omission_recorded_by_fkey;
ALTER TABLE IF EXISTS ONLY kasl.form_reply_token DROP CONSTRAINT IF EXISTS form_reply_token_submission_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.file_vault DROP CONSTRAINT IF EXISTS file_vault_file_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.file_variant DROP CONSTRAINT IF EXISTS file_variant_file_fk;
ALTER TABLE IF EXISTS ONLY kasl.file_og_job DROP CONSTRAINT IF EXISTS file_og_job_file_fk;
ALTER TABLE IF EXISTS ONLY kasl.file_link DROP CONSTRAINT IF EXISTS file_link_file_fk;
ALTER TABLE IF EXISTS ONLY kasl.exposure_finding_item DROP CONSTRAINT IF EXISTS exposure_finding_item_finding_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.comment DROP CONSTRAINT IF EXISTS comment_thread_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.comment DROP CONSTRAINT IF EXISTS comment_parent_fk;
ALTER TABLE IF EXISTS ONLY kasl.comment_notice DROP CONSTRAINT IF EXISTS comment_notice_thread_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_notice DROP CONSTRAINT IF EXISTS comment_notice_parent_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_notice_item DROP CONSTRAINT IF EXISTS comment_notice_item_notice_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_notice_item DROP CONSTRAINT IF EXISTS comment_notice_item_comment_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_member_setting DROP CONSTRAINT IF EXISTS comment_member_setting_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_member_author DROP CONSTRAINT IF EXISTS comment_member_author_member_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_member_author DROP CONSTRAINT IF EXISTS comment_member_author_comment_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_incident_recipient DROP CONSTRAINT IF EXISTS comment_incident_recipient_notice_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_incident_recipient DROP CONSTRAINT IF EXISTS comment_incident_recipient_comment_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_delete_token DROP CONSTRAINT IF EXISTS comment_delete_token_comment_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.board_post DROP CONSTRAINT IF EXISTS board_post_category_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.board_post DROP CONSTRAINT IF EXISTS board_post_board_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.board_description DROP CONSTRAINT IF EXISTS board_description_board_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.board_category_name DROP CONSTRAINT IF EXISTS board_category_name_category_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.board_category DROP CONSTRAINT IF EXISTS board_category_board_id_fkey;
ALTER TABLE IF EXISTS ONLY kasl.admin_user DROP CONSTRAINT IF EXISTS admin_user_role_fk;
ALTER TABLE IF EXISTS ONLY kasl.admin_token DROP CONSTRAINT IF EXISTS admin_token_user_fk;
ALTER TABLE IF EXISTS ONLY kasl.admin_token DROP CONSTRAINT IF EXISTS admin_token_recovery_code_fk;
ALTER TABLE IF EXISTS ONLY kasl.admin_role_permission DROP CONSTRAINT IF EXISTS admin_role_permission_role_fk;
ALTER TABLE IF EXISTS ONLY kasl.admin_recovery_code DROP CONSTRAINT IF EXISTS admin_recovery_code_user_fk;
ALTER TABLE IF EXISTS ONLY kasl.admin_login_ip DROP CONSTRAINT IF EXISTS admin_login_ip_user_fk;
ALTER TABLE IF EXISTS ONLY kasl.admin_credential DROP CONSTRAINT IF EXISTS admin_credential_user_fk;
DROP TRIGGER IF EXISTS board_post_fill_text_tr ON kasl.board_post;
DROP INDEX IF EXISTS site.schema_history_sample_order_s_idx;
DROP INDEX IF EXISTS site.schema_history_member_post_s_idx;
DROP INDEX IF EXISTS site.schema_history_example_post_s_idx;
DROP INDEX IF EXISTS site.schema_history_example_page_s_idx;
DROP INDEX IF EXISTS site.schema_history_example_ordered_s_idx;
DROP INDEX IF EXISTS site.sample_order_member_ix;
DROP INDEX IF EXISTS site.sample_order_completed_ix;
DROP INDEX IF EXISTS site.member_post_member_ix;
DROP INDEX IF EXISTS site.member_post_list_ix;
DROP INDEX IF EXISTS site.example_post_translation_ix;
DROP INDEX IF EXISTS site.example_post_scheduled_ix;
DROP INDEX IF EXISTS site.example_post_public_ix;
DROP INDEX IF EXISTS kasl_retained.trade_record_reference_ix;
DROP INDEX IF EXISTS kasl_retained.trade_record_expires_ix;
DROP INDEX IF EXISTS kasl_retained.hold_snapshot_file_snapshot_idx;
DROP INDEX IF EXISTS kasl_audit.usage_notice_noticed_on_ix;
DROP INDEX IF EXISTS kasl_audit.privacy_training_trained_on_ix;
DROP INDEX IF EXISTS kasl_audit.plan_review_reviewed_on_ix;
DROP INDEX IF EXISTS kasl_audit.plan_review_action_item_ix;
DROP INDEX IF EXISTS kasl_audit.dormant_account_keep_account_ix;
DROP INDEX IF EXISTS kasl_audit.audit_seal_to_id_ux;
DROP INDEX IF EXISTS kasl_audit.audit_log_target_ix;
DROP INDEX IF EXISTS kasl_audit.audit_log_subject_refs_ix;
DROP INDEX IF EXISTS kasl_audit.audit_log_seal_verify_ix;
DROP INDEX IF EXISTS kasl_audit.audit_log_occurred_at_ix;
DROP INDEX IF EXISTS kasl_audit.audit_log_ip_ix;
DROP INDEX IF EXISTS kasl_audit.audit_log_actor_ix;
DROP INDEX IF EXISTS kasl_audit.audit_log_action_ix;
DROP INDEX IF EXISTS kasl_audit.audit_check_subject_ix;
DROP INDEX IF EXISTS kasl_audit.audit_check_recorded_at_ix;
DROP INDEX IF EXISTS kasl_audit.audit_check_log_ix;
DROP INDEX IF EXISTS kasl_audit.audit_check_explanation_ux;
DROP INDEX IF EXISTS kasl_audit.account_review_reviewed_at_ix;
DROP INDEX IF EXISTS kasl_audit.access_review_reviewed_at_ix;
DROP INDEX IF EXISTS kasl.work_hours_exemption_open_ux;
DROP INDEX IF EXISTS kasl.spring_session_ix3;
DROP INDEX IF EXISTS kasl.spring_session_ix2;
DROP INDEX IF EXISTS kasl.spring_session_ix1;
DROP INDEX IF EXISTS kasl.schema_history_s_idx;
DROP INDEX IF EXISTS kasl.schema_history_moderation_s_idx;
DROP INDEX IF EXISTS kasl.schema_history_member_s_idx;
DROP INDEX IF EXISTS kasl.schema_history_comment_s_idx;
DROP INDEX IF EXISTS kasl.schema_history_comment_member_s_idx;
DROP INDEX IF EXISTS kasl.schema_history_board_s_idx;
DROP INDEX IF EXISTS kasl.schema_history_ai_s_idx;
DROP INDEX IF EXISTS kasl.retention_hold_target_ix;
DROP INDEX IF EXISTS kasl.report_target_ix;
DROP INDEX IF EXISTS kasl.report_status_ix;
DROP INDEX IF EXISTS kasl.report_reporter_ix;
DROP INDEX IF EXISTS kasl.report_legal_request_ix;
DROP INDEX IF EXISTS kasl.report_contact_retain_ix;
DROP INDEX IF EXISTS kasl.redirect_new_path_idx;
DROP INDEX IF EXISTS kasl.privacy_request_subject_type_ix;
DROP INDEX IF EXISTS kasl.privacy_request_subject_ix;
DROP INDEX IF EXISTS kasl.privacy_request_received_ix;
DROP INDEX IF EXISTS kasl.privacy_request_open_ix;
DROP INDEX IF EXISTS kasl.privacy_request_hold_ix;
DROP INDEX IF EXISTS kasl.privacy_request_closed_ix;
DROP INDEX IF EXISTS kasl.privacy_recipient_list_ix;
DROP INDEX IF EXISTS kasl.privacy_provision_subject_ix;
DROP INDEX IF EXISTS kasl.privacy_provision_scope_provision_ix;
DROP INDEX IF EXISTS kasl.privacy_provision_recipient_ix;
DROP INDEX IF EXISTS kasl.privacy_provision_list_ix;
DROP INDEX IF EXISTS kasl.privacy_provision_hold_ix;
DROP INDEX IF EXISTS kasl.privacy_incident_notice_incident_ix;
DROP INDEX IF EXISTS kasl.privacy_incident_known_ix;
DROP INDEX IF EXISTS kasl.privacy_incident_form_recipient_submission_ix;
DROP INDEX IF EXISTS kasl.privacy_incident_closed_ix;
DROP INDEX IF EXISTS kasl.popup_zone_item_public_ix;
DROP INDEX IF EXISTS kasl.policy_document_pending_uq;
DROP INDEX IF EXISTS kasl.policy_document_current_uq;
DROP INDEX IF EXISTS kasl.member_upload_member_ix;
DROP INDEX IF EXISTS kasl.member_token_member_ix;
DROP INDEX IF EXISTS kasl.member_status_ix;
DROP INDEX IF EXISTS kasl.member_session_member_ix;
DROP INDEX IF EXISTS kasl.member_session_activity_ix;
DROP INDEX IF EXISTS kasl.member_scheduled_suspension_member_ix;
DROP INDEX IF EXISTS kasl.member_scheduled_suspension_due_ix;
DROP INDEX IF EXISTS kasl.member_login_ip_last_seen_ix;
DROP INDEX IF EXISTS kasl.member_keep_login_session_ix;
DROP INDEX IF EXISTS kasl.member_keep_login_member_ix;
DROP INDEX IF EXISTS kasl.member_keep_login_expires_ix;
DROP INDEX IF EXISTS kasl.member_incident_recipient_member_ix;
DROP INDEX IF EXISTS kasl.member_email_code_member_ix;
DROP INDEX IF EXISTS kasl.member_email_code_expires_ix;
DROP INDEX IF EXISTS kasl.member_credential_member_ix;
DROP INDEX IF EXISTS kasl.member_created_ix;
DROP INDEX IF EXISTS kasl.member_consent_member_ix;
DROP INDEX IF EXISTS kasl.member_consent_active_ux;
DROP INDEX IF EXISTS kasl.maintenance_schedule_single_ux;
DROP INDEX IF EXISTS kasl.maintenance_preview_link_round_idx;
DROP INDEX IF EXISTS kasl.mail_outbox_pending_ix;
DROP INDEX IF EXISTS kasl.mail_outbox_created_ix;
DROP INDEX IF EXISTS kasl.mail_outbox_batch_ix;
DROP INDEX IF EXISTS kasl.legal_request_target_target_ix;
DROP INDEX IF EXISTS kasl.legal_request_target_report_ix;
DROP INDEX IF EXISTS kasl.legal_request_target_author_ix;
DROP INDEX IF EXISTS kasl.legal_request_status_ix;
DROP INDEX IF EXISTS kasl.legal_request_intake_ix;
DROP INDEX IF EXISTS kasl.legal_request_file_vault_ix;
DROP INDEX IF EXISTS kasl.legal_request_event_request_ix;
DROP INDEX IF EXISTS kasl.legal_profile_applied_single_ux;
DROP INDEX IF EXISTS kasl.form_submission_purge_ix;
DROP INDEX IF EXISTS kasl.form_submission_member_ix;
DROP INDEX IF EXISTS kasl.form_submission_list_ix;
DROP INDEX IF EXISTS kasl.form_submission_idempotency_ux;
DROP INDEX IF EXISTS kasl.form_reply_token_submission_ix;
DROP INDEX IF EXISTS kasl.form_reply_token_expires_ix;
DROP INDEX IF EXISTS kasl.file_vault_owner_ix;
DROP INDEX IF EXISTS kasl.file_vault_file_ix;
DROP INDEX IF EXISTS kasl.file_slot_ix;
DROP INDEX IF EXISTS kasl.file_sha256_ix;
DROP INDEX IF EXISTS kasl.file_quarantined_ix;
DROP INDEX IF EXISTS kasl.file_purge_job_next_ix;
DROP INDEX IF EXISTS kasl.file_og_job_pending_ix;
DROP INDEX IF EXISTS kasl.file_link_requested_ix;
DROP INDEX IF EXISTS kasl.file_link_file_ix;
DROP INDEX IF EXISTS kasl.file_created_ix;
DROP INDEX IF EXISTS kasl.exposure_finding_status_ix;
DROP INDEX IF EXISTS kasl.content_tag_key_ix;
DROP INDEX IF EXISTS kasl.comment_thread_ix;
DROP INDEX IF EXISTS kasl.comment_replies_ix;
DROP INDEX IF EXISTS kasl.comment_pending_ix;
DROP INDEX IF EXISTS kasl.comment_notice_thread_ix;
DROP INDEX IF EXISTS kasl.comment_notice_reply_ux;
DROP INDEX IF EXISTS kasl.comment_notice_recipient_ix;
DROP INDEX IF EXISTS kasl.comment_notice_post_ux;
DROP INDEX IF EXISTS kasl.comment_notice_parent_ix;
DROP INDEX IF EXISTS kasl.comment_notice_item_notice_ix;
DROP INDEX IF EXISTS kasl.comment_notice_due_ix;
DROP INDEX IF EXISTS kasl.comment_member_author_member_ix;
DROP INDEX IF EXISTS kasl.comment_ip_hash_ix;
DROP INDEX IF EXISTS kasl.comment_incident_recipient_comment_ix;
DROP INDEX IF EXISTS kasl.comment_email_code_expires_ix;
DROP INDEX IF EXISTS kasl.comment_deleted_ix;
DROP INDEX IF EXISTS kasl.comment_delete_token_expires_ix;
DROP INDEX IF EXISTS kasl.comment_delete_token_comment_ix;
DROP INDEX IF EXISTS kasl.comment_created_ix;
DROP INDEX IF EXISTS kasl.comment_block_ip_hash_ix;
DROP INDEX IF EXISTS kasl.board_post_translation_ix;
DROP INDEX IF EXISTS kasl.board_post_scheduled_ix;
DROP INDEX IF EXISTS kasl.board_post_public_ix;
DROP INDEX IF EXISTS kasl.board_post_public_all_ix;
DROP INDEX IF EXISTS kasl.board_post_category_ix;
DROP INDEX IF EXISTS kasl.board_post_board_ix;
DROP INDEX IF EXISTS kasl.board_category_board_ix;
DROP INDEX IF EXISTS kasl.ai_usage_started_ix;
DROP INDEX IF EXISTS kasl.ai_usage_profile_ix;
DROP INDEX IF EXISTS kasl.ai_usage_actor_ix;
DROP INDEX IF EXISTS kasl.ai_action_nonce_expires_ix;
DROP INDEX IF EXISTS kasl.admin_user_role_ix;
DROP INDEX IF EXISTS kasl.admin_token_user_ix;
DROP INDEX IF EXISTS kasl.admin_token_recovery_code_ix;
DROP INDEX IF EXISTS kasl.admin_role_system_ux;
DROP INDEX IF EXISTS kasl.admin_recovery_code_user_ix;
DROP INDEX IF EXISTS kasl.admin_credential_user_ix;
DROP INDEX IF EXISTS kasl.accessibility_mark_single_ux;
ALTER TABLE IF EXISTS ONLY site.schema_history_sample_order DROP CONSTRAINT IF EXISTS schema_history_sample_order_pk;
ALTER TABLE IF EXISTS ONLY site.schema_history_member_post DROP CONSTRAINT IF EXISTS schema_history_member_post_pk;
ALTER TABLE IF EXISTS ONLY site.schema_history_example_post DROP CONSTRAINT IF EXISTS schema_history_example_post_pk;
ALTER TABLE IF EXISTS ONLY site.schema_history_example_page DROP CONSTRAINT IF EXISTS schema_history_example_page_pk;
ALTER TABLE IF EXISTS ONLY site.schema_history_example_ordered DROP CONSTRAINT IF EXISTS schema_history_example_ordered_pk;
ALTER TABLE IF EXISTS ONLY site.sample_order DROP CONSTRAINT IF EXISTS sample_order_pkey;
ALTER TABLE IF EXISTS ONLY site.sample_order DROP CONSTRAINT IF EXISTS sample_order_number_uq;
ALTER TABLE IF EXISTS ONLY site.member_post DROP CONSTRAINT IF EXISTS member_post_pkey;
ALTER TABLE IF EXISTS ONLY site.example_post DROP CONSTRAINT IF EXISTS example_post_pkey;
ALTER TABLE IF EXISTS ONLY site.example_page DROP CONSTRAINT IF EXISTS example_page_pkey;
ALTER TABLE IF EXISTS ONLY site.example_page DROP CONSTRAINT IF EXISTS example_page_locale_ux;
ALTER TABLE IF EXISTS ONLY site.example_ordered DROP CONSTRAINT IF EXISTS example_ordered_pkey;
ALTER TABLE IF EXISTS ONLY kasl_retained.trade_record DROP CONSTRAINT IF EXISTS trade_record_source_uq;
ALTER TABLE IF EXISTS ONLY kasl_retained.trade_record DROP CONSTRAINT IF EXISTS trade_record_pkey;
ALTER TABLE IF EXISTS ONLY kasl_retained.hold_snapshot DROP CONSTRAINT IF EXISTS hold_snapshot_target_uq;
ALTER TABLE IF EXISTS ONLY kasl_retained.hold_snapshot DROP CONSTRAINT IF EXISTS hold_snapshot_pkey;
ALTER TABLE IF EXISTS ONLY kasl_retained.hold_snapshot_file DROP CONSTRAINT IF EXISTS hold_snapshot_file_vault_uq;
ALTER TABLE IF EXISTS ONLY kasl_retained.hold_snapshot_file DROP CONSTRAINT IF EXISTS hold_snapshot_file_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.usage_notice_target DROP CONSTRAINT IF EXISTS usage_notice_target_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.usage_notice DROP CONSTRAINT IF EXISTS usage_notice_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.scale_duty_check DROP CONSTRAINT IF EXISTS scale_duty_check_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.privacy_training DROP CONSTRAINT IF EXISTS privacy_training_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.privacy_training_attendee DROP CONSTRAINT IF EXISTS privacy_training_attendee_uq;
ALTER TABLE IF EXISTS ONLY kasl_audit.privacy_training_attendee DROP CONSTRAINT IF EXISTS privacy_training_attendee_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.plan_review DROP CONSTRAINT IF EXISTS plan_review_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.plan_review_item DROP CONSTRAINT IF EXISTS plan_review_item_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.plan_review_item DROP CONSTRAINT IF EXISTS plan_review_item_key_uq;
ALTER TABLE IF EXISTS ONLY kasl_audit.plan_review_action DROP CONSTRAINT IF EXISTS plan_review_action_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.malware_scan_log DROP CONSTRAINT IF EXISTS malware_scan_log_result_uq;
ALTER TABLE IF EXISTS ONLY kasl_audit.malware_scan_log DROP CONSTRAINT IF EXISTS malware_scan_log_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.dormant_account_keep DROP CONSTRAINT IF EXISTS dormant_account_keep_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.audit_seal DROP CONSTRAINT IF EXISTS audit_seal_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.audit_log DROP CONSTRAINT IF EXISTS audit_log_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.audit_check DROP CONSTRAINT IF EXISTS audit_check_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.account_review DROP CONSTRAINT IF EXISTS account_review_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.account_review_item DROP CONSTRAINT IF EXISTS account_review_item_pkey;
ALTER TABLE IF EXISTS ONLY kasl_audit.account_review_item DROP CONSTRAINT IF EXISTS account_review_item_account_uq;
ALTER TABLE IF EXISTS ONLY kasl_audit.access_review DROP CONSTRAINT IF EXISTS access_review_pkey;
ALTER TABLE IF EXISTS ONLY kasl.work_hours DROP CONSTRAINT IF EXISTS work_hours_pkey;
ALTER TABLE IF EXISTS ONLY kasl.work_hours DROP CONSTRAINT IF EXISTS work_hours_from_ux;
ALTER TABLE IF EXISTS ONLY kasl.work_hours_exemption DROP CONSTRAINT IF EXISTS work_hours_exemption_pkey;
ALTER TABLE IF EXISTS ONLY kasl.work_hours_day DROP CONSTRAINT IF EXISTS work_hours_day_pkey;
ALTER TABLE IF EXISTS ONLY kasl.view_count DROP CONSTRAINT IF EXISTS view_count_pk;
ALTER TABLE IF EXISTS ONLY kasl.trash_retention_restart DROP CONSTRAINT IF EXISTS trash_retention_restart_pkey;
ALTER TABLE IF EXISTS ONLY kasl.spring_session DROP CONSTRAINT IF EXISTS spring_session_pk;
ALTER TABLE IF EXISTS ONLY kasl.spring_session_attributes DROP CONSTRAINT IF EXISTS spring_session_attributes_pk;
ALTER TABLE IF EXISTS ONLY kasl.site_holiday DROP CONSTRAINT IF EXISTS site_holiday_pkey;
ALTER TABLE IF EXISTS ONLY kasl.site_holiday DROP CONSTRAINT IF EXISTS site_holiday_day_ux;
ALTER TABLE IF EXISTS ONLY kasl.site_holiday_check DROP CONSTRAINT IF EXISTS site_holiday_check_pkey;
ALTER TABLE IF EXISTS ONLY kasl.shedlock DROP CONSTRAINT IF EXISTS shedlock_pkey;
ALTER TABLE IF EXISTS ONLY kasl.setting DROP CONSTRAINT IF EXISTS setting_pk;
ALTER TABLE IF EXISTS ONLY kasl.schema_history DROP CONSTRAINT IF EXISTS schema_history_pk;
ALTER TABLE IF EXISTS ONLY kasl.schema_history_moderation DROP CONSTRAINT IF EXISTS schema_history_moderation_pk;
ALTER TABLE IF EXISTS ONLY kasl.schema_history_member DROP CONSTRAINT IF EXISTS schema_history_member_pk;
ALTER TABLE IF EXISTS ONLY kasl.schema_history_comment DROP CONSTRAINT IF EXISTS schema_history_comment_pk;
ALTER TABLE IF EXISTS ONLY kasl.schema_history_comment_member DROP CONSTRAINT IF EXISTS schema_history_comment_member_pk;
ALTER TABLE IF EXISTS ONLY kasl.schema_history_board DROP CONSTRAINT IF EXISTS schema_history_board_pk;
ALTER TABLE IF EXISTS ONLY kasl.schema_history_ai DROP CONSTRAINT IF EXISTS schema_history_ai_pk;
ALTER TABLE IF EXISTS ONLY kasl.scheduled_publish_failure DROP CONSTRAINT IF EXISTS scheduled_publish_failure_pk;
ALTER TABLE IF EXISTS ONLY kasl.retention_setting_applied DROP CONSTRAINT IF EXISTS retention_setting_applied_pkey;
ALTER TABLE IF EXISTS ONLY kasl.retention_hold DROP CONSTRAINT IF EXISTS retention_hold_pkey;
ALTER TABLE IF EXISTS ONLY kasl.retention_hold_grace DROP CONSTRAINT IF EXISTS retention_hold_grace_pkey;
ALTER TABLE IF EXISTS ONLY kasl.report DROP CONSTRAINT IF EXISTS report_pkey;
ALTER TABLE IF EXISTS ONLY kasl.report_contact DROP CONSTRAINT IF EXISTS report_contact_pkey;
ALTER TABLE IF EXISTS ONLY kasl.replay_run DROP CONSTRAINT IF EXISTS replay_run_pkey;
ALTER TABLE IF EXISTS ONLY kasl.redirect DROP CONSTRAINT IF EXISTS redirect_pkey;
ALTER TABLE IF EXISTS ONLY kasl.redirect DROP CONSTRAINT IF EXISTS redirect_old_path_uq;
ALTER TABLE IF EXISTS ONLY kasl.rate_limit DROP CONSTRAINT IF EXISTS rate_limit_pk;
ALTER TABLE IF EXISTS ONLY kasl.privacy_request_withdrawn DROP CONSTRAINT IF EXISTS privacy_request_withdrawn_pkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_request_unlisted_check DROP CONSTRAINT IF EXISTS privacy_request_unlisted_check_pkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_request_subject DROP CONSTRAINT IF EXISTS privacy_request_subject_pkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_request_recipient_check DROP CONSTRAINT IF EXISTS privacy_request_recipient_check_pkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_request DROP CONSTRAINT IF EXISTS privacy_request_pkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_request_content DROP CONSTRAINT IF EXISTS privacy_request_content_ux;
ALTER TABLE IF EXISTS ONLY kasl.privacy_request_content DROP CONSTRAINT IF EXISTS privacy_request_content_pkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_recipient_revision DROP CONSTRAINT IF EXISTS privacy_recipient_revision_pkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_recipient DROP CONSTRAINT IF EXISTS privacy_recipient_pkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_provision_subject DROP CONSTRAINT IF EXISTS privacy_provision_subject_pkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_provision_scope DROP CONSTRAINT IF EXISTS privacy_provision_scope_pkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_provision DROP CONSTRAINT IF EXISTS privacy_provision_pkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_incident DROP CONSTRAINT IF EXISTS privacy_incident_pkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_incident_notice DROP CONSTRAINT IF EXISTS privacy_incident_notice_pkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_incident_notice_draft DROP CONSTRAINT IF EXISTS privacy_incident_notice_draft_pkey;
ALTER TABLE IF EXISTS ONLY kasl.privacy_incident_notice DROP CONSTRAINT IF EXISTS privacy_incident_notice_batch_ux;
ALTER TABLE IF EXISTS ONLY kasl.privacy_incident_form_recipient DROP CONSTRAINT IF EXISTS privacy_incident_form_recipient_ux;
ALTER TABLE IF EXISTS ONLY kasl.privacy_incident_form_recipient DROP CONSTRAINT IF EXISTS privacy_incident_form_recipient_pkey;
ALTER TABLE IF EXISTS ONLY kasl.popup_zone_item DROP CONSTRAINT IF EXISTS popup_zone_item_pkey;
ALTER TABLE IF EXISTS ONLY kasl.policy_document DROP CONSTRAINT IF EXISTS policy_document_pkey;
ALTER TABLE IF EXISTS ONLY kasl.policy_document DROP CONSTRAINT IF EXISTS policy_document_kind_version_uq;
ALTER TABLE IF EXISTS ONLY kasl.member_usage_notice_refusal DROP CONSTRAINT IF EXISTS member_usage_notice_refusal_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member_upload DROP CONSTRAINT IF EXISTS member_upload_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member_upload DROP CONSTRAINT IF EXISTS member_upload_file_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_token DROP CONSTRAINT IF EXISTS member_token_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member_token DROP CONSTRAINT IF EXISTS member_token_hash_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_terms_history DROP CONSTRAINT IF EXISTS member_terms_history_pk;
ALTER TABLE IF EXISTS ONLY kasl.member_social DROP CONSTRAINT IF EXISTS member_social_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member_social DROP CONSTRAINT IF EXISTS member_social_member_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_social DROP CONSTRAINT IF EXISTS member_social_account_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_session DROP CONSTRAINT IF EXISTS member_session_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member_session DROP CONSTRAINT IF EXISTS member_session_hash_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_scheduled_suspension DROP CONSTRAINT IF EXISTS member_scheduled_suspension_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member_reset_notice DROP CONSTRAINT IF EXISTS member_reset_notice_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member DROP CONSTRAINT IF EXISTS member_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member_passkey_handle DROP CONSTRAINT IF EXISTS member_passkey_handle_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_passkey_handle DROP CONSTRAINT IF EXISTS member_passkey_handle_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member DROP CONSTRAINT IF EXISTS member_nickname_key_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_login_ip DROP CONSTRAINT IF EXISTS member_login_ip_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_login_ip DROP CONSTRAINT IF EXISTS member_login_ip_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member_keep_login DROP CONSTRAINT IF EXISTS member_keep_login_series_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_keep_login DROP CONSTRAINT IF EXISTS member_keep_login_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member_job_state DROP CONSTRAINT IF EXISTS member_job_state_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member_job_state DROP CONSTRAINT IF EXISTS member_job_state_job_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_invite DROP CONSTRAINT IF EXISTS member_invite_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member_invite DROP CONSTRAINT IF EXISTS member_invite_hash_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_invite DROP CONSTRAINT IF EXISTS member_invite_email_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_incident_recipient DROP CONSTRAINT IF EXISTS member_incident_recipient_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_incident_recipient DROP CONSTRAINT IF EXISTS member_incident_recipient_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member_identity DROP CONSTRAINT IF EXISTS member_identity_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member_identity DROP CONSTRAINT IF EXISTS member_identity_di_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_guardian DROP CONSTRAINT IF EXISTS member_guardian_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member DROP CONSTRAINT IF EXISTS member_email_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_email_code DROP CONSTRAINT IF EXISTS member_email_code_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member_email_code DROP CONSTRAINT IF EXISTS member_email_code_binding_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_credential DROP CONSTRAINT IF EXISTS member_credential_pkey;
ALTER TABLE IF EXISTS ONLY kasl.member_credential DROP CONSTRAINT IF EXISTS member_credential_id_ux;
ALTER TABLE IF EXISTS ONLY kasl.member_consent DROP CONSTRAINT IF EXISTS member_consent_pkey;
ALTER TABLE IF EXISTS ONLY kasl.maintenance_schedule DROP CONSTRAINT IF EXISTS maintenance_schedule_pkey;
ALTER TABLE IF EXISTS ONLY kasl.maintenance_preview_round DROP CONSTRAINT IF EXISTS maintenance_preview_round_pkey;
ALTER TABLE IF EXISTS ONLY kasl.maintenance_preview_link DROP CONSTRAINT IF EXISTS maintenance_preview_link_token_hash_key;
ALTER TABLE IF EXISTS ONLY kasl.maintenance_preview_link DROP CONSTRAINT IF EXISTS maintenance_preview_link_pkey;
ALTER TABLE IF EXISTS ONLY kasl.mail_outbox DROP CONSTRAINT IF EXISTS mail_outbox_pkey;
ALTER TABLE IF EXISTS ONLY kasl.mail_health DROP CONSTRAINT IF EXISTS mail_health_pkey;
ALTER TABLE IF EXISTS ONLY kasl.mail_batch DROP CONSTRAINT IF EXISTS mail_batch_pkey;
ALTER TABLE IF EXISTS ONLY kasl.legal_request_target DROP CONSTRAINT IF EXISTS legal_request_target_ux;
ALTER TABLE IF EXISTS ONLY kasl.legal_request_target DROP CONSTRAINT IF EXISTS legal_request_target_pkey;
ALTER TABLE IF EXISTS ONLY kasl.legal_request DROP CONSTRAINT IF EXISTS legal_request_pkey;
ALTER TABLE IF EXISTS ONLY kasl.legal_request_file DROP CONSTRAINT IF EXISTS legal_request_file_vault_ux;
ALTER TABLE IF EXISTS ONLY kasl.legal_request_file DROP CONSTRAINT IF EXISTS legal_request_file_pkey;
ALTER TABLE IF EXISTS ONLY kasl.legal_request_event DROP CONSTRAINT IF EXISTS legal_request_event_pkey;
ALTER TABLE IF EXISTS ONLY kasl.legal_request_contact DROP CONSTRAINT IF EXISTS legal_request_contact_pkey;
ALTER TABLE IF EXISTS ONLY kasl.legal_profile_applied DROP CONSTRAINT IF EXISTS legal_profile_applied_pkey;
ALTER TABLE IF EXISTS ONLY kasl.launch_step_deferral DROP CONSTRAINT IF EXISTS launch_step_deferral_pkey;
ALTER TABLE IF EXISTS ONLY kasl.ip_access_rule DROP CONSTRAINT IF EXISTS ip_access_rule_pkey;
ALTER TABLE IF EXISTS ONLY kasl.ip_access_rule DROP CONSTRAINT IF EXISTS ip_access_rule_kind_cidr_uq;
ALTER TABLE IF EXISTS ONLY kasl.internal_plan_read DROP CONSTRAINT IF EXISTS internal_plan_read_pk;
ALTER TABLE IF EXISTS ONLY kasl.internal_plan_omission DROP CONSTRAINT IF EXISTS internal_plan_omission_pkey;
ALTER TABLE IF EXISTS ONLY kasl.image_slot_state DROP CONSTRAINT IF EXISTS image_slot_state_pkey;
ALTER TABLE IF EXISTS ONLY kasl.host_job_missing DROP CONSTRAINT IF EXISTS host_job_missing_pkey;
ALTER TABLE IF EXISTS ONLY kasl.form_submission DROP CONSTRAINT IF EXISTS form_submission_pkey;
ALTER TABLE IF EXISTS ONLY kasl.form_reply_token DROP CONSTRAINT IF EXISTS form_reply_token_pkey;
ALTER TABLE IF EXISTS ONLY kasl.form_reply_token DROP CONSTRAINT IF EXISTS form_reply_token_hash_ux;
ALTER TABLE IF EXISTS ONLY kasl.file_vault DROP CONSTRAINT IF EXISTS file_vault_pkey;
ALTER TABLE IF EXISTS ONLY kasl.file_vault DROP CONSTRAINT IF EXISTS file_vault_name_ux;
ALTER TABLE IF EXISTS ONLY kasl.file_variant DROP CONSTRAINT IF EXISTS file_variant_storage_key_ux;
ALTER TABLE IF EXISTS ONLY kasl.file_variant DROP CONSTRAINT IF EXISTS file_variant_pkey;
ALTER TABLE IF EXISTS ONLY kasl.file_variant DROP CONSTRAINT IF EXISTS file_variant_name_ux;
ALTER TABLE IF EXISTS ONLY kasl.file_upload_block_alert DROP CONSTRAINT IF EXISTS file_upload_block_alert_pkey;
ALTER TABLE IF EXISTS ONLY kasl.file DROP CONSTRAINT IF EXISTS file_storage_key_ux;
ALTER TABLE IF EXISTS ONLY kasl.file_purge_job DROP CONSTRAINT IF EXISTS file_purge_job_pkey;
ALTER TABLE IF EXISTS ONLY kasl.file DROP CONSTRAINT IF EXISTS file_public_id_ux;
ALTER TABLE IF EXISTS ONLY kasl.file DROP CONSTRAINT IF EXISTS file_pkey;
ALTER TABLE IF EXISTS ONLY kasl.file_owner DROP CONSTRAINT IF EXISTS file_owner_pk;
ALTER TABLE IF EXISTS ONLY kasl.file_og_job DROP CONSTRAINT IF EXISTS file_og_job_ux;
ALTER TABLE IF EXISTS ONLY kasl.file_og_job DROP CONSTRAINT IF EXISTS file_og_job_pkey;
ALTER TABLE IF EXISTS ONLY kasl.file_link DROP CONSTRAINT IF EXISTS file_link_ux;
ALTER TABLE IF EXISTS ONLY kasl.file_link DROP CONSTRAINT IF EXISTS file_link_pkey;
ALTER TABLE IF EXISTS ONLY kasl.exposure_scan_cursor DROP CONSTRAINT IF EXISTS exposure_scan_cursor_pkey;
ALTER TABLE IF EXISTS ONLY kasl.exposure_finding DROP CONSTRAINT IF EXISTS exposure_finding_target_ux;
ALTER TABLE IF EXISTS ONLY kasl.exposure_finding DROP CONSTRAINT IF EXISTS exposure_finding_pkey;
ALTER TABLE IF EXISTS ONLY kasl.exposure_finding_item DROP CONSTRAINT IF EXISTS exposure_finding_item_pkey;
ALTER TABLE IF EXISTS ONLY kasl.exposure_allow_value DROP CONSTRAINT IF EXISTS exposure_allow_value_pkey;
ALTER TABLE IF EXISTS ONLY kasl.content_tag DROP CONSTRAINT IF EXISTS content_tag_pk;
ALTER TABLE IF EXISTS ONLY kasl.content_purge_hold DROP CONSTRAINT IF EXISTS content_purge_hold_pk;
ALTER TABLE IF EXISTS ONLY kasl.comment_thread DROP CONSTRAINT IF EXISTS comment_thread_pkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_thread DROP CONSTRAINT IF EXISTS comment_thread_owner_ux;
ALTER TABLE IF EXISTS ONLY kasl.comment_target_setting DROP CONSTRAINT IF EXISTS comment_target_setting_pkey;
ALTER TABLE IF EXISTS ONLY kasl.comment DROP CONSTRAINT IF EXISTS comment_pkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_notice DROP CONSTRAINT IF EXISTS comment_notice_pkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_notice_item DROP CONSTRAINT IF EXISTS comment_notice_item_pkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_member_setting DROP CONSTRAINT IF EXISTS comment_member_setting_pkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_member_author DROP CONSTRAINT IF EXISTS comment_member_author_pkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_incident_recipient DROP CONSTRAINT IF EXISTS comment_incident_recipient_ux;
ALTER TABLE IF EXISTS ONLY kasl.comment_incident_recipient DROP CONSTRAINT IF EXISTS comment_incident_recipient_pkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_email_code DROP CONSTRAINT IF EXISTS comment_email_code_pkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_email_code DROP CONSTRAINT IF EXISTS comment_email_code_binding_ux;
ALTER TABLE IF EXISTS ONLY kasl.comment DROP CONSTRAINT IF EXISTS comment_depth_ux;
ALTER TABLE IF EXISTS ONLY kasl.comment_delete_token DROP CONSTRAINT IF EXISTS comment_delete_token_pkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_delete_token DROP CONSTRAINT IF EXISTS comment_delete_token_hash_ux;
ALTER TABLE IF EXISTS ONLY kasl.comment_block DROP CONSTRAINT IF EXISTS comment_block_pkey;
ALTER TABLE IF EXISTS ONLY kasl.comment_banned_word DROP CONSTRAINT IF EXISTS comment_banned_word_ux;
ALTER TABLE IF EXISTS ONLY kasl.comment_banned_word DROP CONSTRAINT IF EXISTS comment_banned_word_pkey;
ALTER TABLE IF EXISTS ONLY kasl.board DROP CONSTRAINT IF EXISTS board_slug_uq;
ALTER TABLE IF EXISTS ONLY kasl.board_post DROP CONSTRAINT IF EXISTS board_post_pkey;
ALTER TABLE IF EXISTS ONLY kasl.board DROP CONSTRAINT IF EXISTS board_pkey;
ALTER TABLE IF EXISTS ONLY kasl.board_description DROP CONSTRAINT IF EXISTS board_description_pk;
ALTER TABLE IF EXISTS ONLY kasl.board_category DROP CONSTRAINT IF EXISTS board_category_pkey;
ALTER TABLE IF EXISTS ONLY kasl.board_category_name DROP CONSTRAINT IF EXISTS board_category_name_pk;
ALTER TABLE IF EXISTS ONLY kasl.backup_exclusion DROP CONSTRAINT IF EXISTS backup_exclusion_pk;
ALTER TABLE IF EXISTS ONLY kasl.app_start DROP CONSTRAINT IF EXISTS app_start_pkey;
ALTER TABLE IF EXISTS ONLY kasl.ai_usage DROP CONSTRAINT IF EXISTS ai_usage_pkey;
ALTER TABLE IF EXISTS ONLY kasl.ai_assistant_stat DROP CONSTRAINT IF EXISTS ai_assistant_stat_pkey;
ALTER TABLE IF EXISTS ONLY kasl.ai_assist DROP CONSTRAINT IF EXISTS ai_assist_pkey;
ALTER TABLE IF EXISTS ONLY kasl.ai_action_nonce DROP CONSTRAINT IF EXISTS ai_action_nonce_pkey;
ALTER TABLE IF EXISTS ONLY kasl.admin_user DROP CONSTRAINT IF EXISTS admin_user_username_ux;
ALTER TABLE IF EXISTS ONLY kasl.admin_user DROP CONSTRAINT IF EXISTS admin_user_pkey;
ALTER TABLE IF EXISTS ONLY kasl.admin_user DROP CONSTRAINT IF EXISTS admin_user_handle_ux;
ALTER TABLE IF EXISTS ONLY kasl.admin_token DROP CONSTRAINT IF EXISTS admin_token_pkey;
ALTER TABLE IF EXISTS ONLY kasl.admin_token DROP CONSTRAINT IF EXISTS admin_token_hash_ux;
ALTER TABLE IF EXISTS ONLY kasl.admin_role DROP CONSTRAINT IF EXISTS admin_role_pkey;
ALTER TABLE IF EXISTS ONLY kasl.admin_role_permission DROP CONSTRAINT IF EXISTS admin_role_permission_ux;
ALTER TABLE IF EXISTS ONLY kasl.admin_role_permission DROP CONSTRAINT IF EXISTS admin_role_permission_pkey;
ALTER TABLE IF EXISTS ONLY kasl.admin_role DROP CONSTRAINT IF EXISTS admin_role_name_ux;
ALTER TABLE IF EXISTS ONLY kasl.admin_recovery_code DROP CONSTRAINT IF EXISTS admin_recovery_code_pkey;
ALTER TABLE IF EXISTS ONLY kasl.admin_menu_super_admin_only DROP CONSTRAINT IF EXISTS admin_menu_super_admin_only_pkey;
ALTER TABLE IF EXISTS ONLY kasl.admin_login_ip DROP CONSTRAINT IF EXISTS admin_login_ip_pk;
ALTER TABLE IF EXISTS ONLY kasl.admin_credential DROP CONSTRAINT IF EXISTS admin_credential_pkey;
ALTER TABLE IF EXISTS ONLY kasl.admin_credential DROP CONSTRAINT IF EXISTS admin_credential_credential_id_ux;
ALTER TABLE IF EXISTS ONLY kasl.accessibility_mark DROP CONSTRAINT IF EXISTS accessibility_mark_pkey;
DROP TABLE IF EXISTS site.schema_history_sample_order;
DROP TABLE IF EXISTS site.schema_history_member_post;
DROP TABLE IF EXISTS site.schema_history_example_post;
DROP TABLE IF EXISTS site.schema_history_example_page;
DROP TABLE IF EXISTS site.schema_history_example_ordered;
DROP TABLE IF EXISTS site.sample_order;
DROP TABLE IF EXISTS site.member_post;
DROP TABLE IF EXISTS site.example_post;
DROP TABLE IF EXISTS site.example_page;
DROP TABLE IF EXISTS site.example_ordered;
DROP TABLE IF EXISTS kasl_retained.trade_record;
DROP TABLE IF EXISTS kasl_retained.hold_snapshot_file;
DROP TABLE IF EXISTS kasl_retained.hold_snapshot;
DROP TABLE IF EXISTS kasl_audit.usage_notice_target;
DROP TABLE IF EXISTS kasl_audit.usage_notice;
DROP TABLE IF EXISTS kasl_audit.scale_duty_check;
DROP TABLE IF EXISTS kasl_audit.privacy_training_attendee;
DROP TABLE IF EXISTS kasl_audit.privacy_training;
DROP TABLE IF EXISTS kasl_audit.plan_review_item;
DROP TABLE IF EXISTS kasl_audit.plan_review_action;
DROP TABLE IF EXISTS kasl_audit.plan_review;
DROP TABLE IF EXISTS kasl_audit.malware_scan_log;
DROP TABLE IF EXISTS kasl_audit.dormant_account_keep;
DROP TABLE IF EXISTS kasl_audit.audit_seal;
DROP TABLE IF EXISTS kasl_audit.audit_log;
DROP TABLE IF EXISTS kasl_audit.audit_check;
DROP TABLE IF EXISTS kasl_audit.account_review_item;
DROP TABLE IF EXISTS kasl_audit.account_review;
DROP TABLE IF EXISTS kasl_audit.access_review;
DROP TABLE IF EXISTS kasl.work_hours_exemption;
DROP TABLE IF EXISTS kasl.work_hours_day;
DROP TABLE IF EXISTS kasl.work_hours;
DROP TABLE IF EXISTS kasl.view_count;
DROP TABLE IF EXISTS kasl.trash_retention_restart;
DROP TABLE IF EXISTS kasl.spring_session_attributes;
DROP TABLE IF EXISTS kasl.spring_session;
DROP TABLE IF EXISTS kasl.site_holiday_check;
DROP TABLE IF EXISTS kasl.site_holiday;
DROP TABLE IF EXISTS kasl.shedlock;
DROP TABLE IF EXISTS kasl.setting;
DROP TABLE IF EXISTS kasl.schema_history_moderation;
DROP TABLE IF EXISTS kasl.schema_history_member;
DROP TABLE IF EXISTS kasl.schema_history_comment_member;
DROP TABLE IF EXISTS kasl.schema_history_comment;
DROP TABLE IF EXISTS kasl.schema_history_board;
DROP TABLE IF EXISTS kasl.schema_history_ai;
DROP TABLE IF EXISTS kasl.schema_history;
DROP TABLE IF EXISTS kasl.scheduled_publish_failure;
DROP TABLE IF EXISTS kasl.retention_setting_applied;
DROP TABLE IF EXISTS kasl.retention_hold_grace;
DROP TABLE IF EXISTS kasl.retention_hold;
DROP TABLE IF EXISTS kasl.report_contact;
DROP TABLE IF EXISTS kasl.report;
DROP TABLE IF EXISTS kasl.replay_run;
DROP TABLE IF EXISTS kasl.redirect;
DROP TABLE IF EXISTS kasl.rate_limit;
DROP TABLE IF EXISTS kasl.privacy_request_withdrawn;
DROP TABLE IF EXISTS kasl.privacy_request_unlisted_check;
DROP TABLE IF EXISTS kasl.privacy_request_subject;
DROP TABLE IF EXISTS kasl.privacy_request_recipient_check;
DROP TABLE IF EXISTS kasl.privacy_request_content;
DROP TABLE IF EXISTS kasl.privacy_request;
DROP TABLE IF EXISTS kasl.privacy_recipient_revision;
DROP TABLE IF EXISTS kasl.privacy_recipient;
DROP TABLE IF EXISTS kasl.privacy_provision_subject;
DROP TABLE IF EXISTS kasl.privacy_provision_scope;
DROP TABLE IF EXISTS kasl.privacy_provision;
DROP TABLE IF EXISTS kasl.privacy_incident_notice_draft;
DROP TABLE IF EXISTS kasl.privacy_incident_notice;
DROP TABLE IF EXISTS kasl.privacy_incident_form_recipient;
DROP TABLE IF EXISTS kasl.privacy_incident;
DROP TABLE IF EXISTS kasl.popup_zone_item;
DROP TABLE IF EXISTS kasl.policy_document;
DROP TABLE IF EXISTS kasl.member_usage_notice_refusal;
DROP TABLE IF EXISTS kasl.member_upload;
DROP TABLE IF EXISTS kasl.member_token;
DROP TABLE IF EXISTS kasl.member_terms_history;
DROP TABLE IF EXISTS kasl.member_social;
DROP TABLE IF EXISTS kasl.member_session;
DROP TABLE IF EXISTS kasl.member_scheduled_suspension;
DROP TABLE IF EXISTS kasl.member_reset_notice;
DROP TABLE IF EXISTS kasl.member_passkey_handle;
DROP TABLE IF EXISTS kasl.member_login_ip;
DROP TABLE IF EXISTS kasl.member_keep_login;
DROP TABLE IF EXISTS kasl.member_job_state;
DROP TABLE IF EXISTS kasl.member_invite;
DROP TABLE IF EXISTS kasl.member_incident_recipient;
DROP TABLE IF EXISTS kasl.member_identity;
DROP TABLE IF EXISTS kasl.member_guardian;
DROP TABLE IF EXISTS kasl.member_email_code;
DROP TABLE IF EXISTS kasl.member_credential;
DROP TABLE IF EXISTS kasl.member_consent;
DROP TABLE IF EXISTS kasl.member;
DROP TABLE IF EXISTS kasl.maintenance_schedule;
DROP TABLE IF EXISTS kasl.maintenance_preview_round;
DROP TABLE IF EXISTS kasl.maintenance_preview_link;
DROP TABLE IF EXISTS kasl.mail_outbox;
DROP TABLE IF EXISTS kasl.mail_health;
DROP TABLE IF EXISTS kasl.mail_batch;
DROP TABLE IF EXISTS kasl.legal_request_target;
DROP SEQUENCE IF EXISTS kasl.legal_request_intake_seq;
DROP TABLE IF EXISTS kasl.legal_request_file;
DROP TABLE IF EXISTS kasl.legal_request_event;
DROP TABLE IF EXISTS kasl.legal_request_contact;
DROP TABLE IF EXISTS kasl.legal_request;
DROP TABLE IF EXISTS kasl.legal_profile_applied;
DROP TABLE IF EXISTS kasl.launch_step_deferral;
DROP TABLE IF EXISTS kasl.ip_access_rule;
DROP TABLE IF EXISTS kasl.internal_plan_read;
DROP TABLE IF EXISTS kasl.internal_plan_omission;
DROP TABLE IF EXISTS kasl.image_slot_state;
DROP TABLE IF EXISTS kasl.host_job_missing;
DROP TABLE IF EXISTS kasl.form_submission;
DROP TABLE IF EXISTS kasl.form_reply_token;
DROP TABLE IF EXISTS kasl.file_vault;
DROP TABLE IF EXISTS kasl.file_variant;
DROP TABLE IF EXISTS kasl.file_upload_block_alert;
DROP TABLE IF EXISTS kasl.file_purge_job;
DROP TABLE IF EXISTS kasl.file_owner;
DROP TABLE IF EXISTS kasl.file_og_job;
DROP TABLE IF EXISTS kasl.file_link;
DROP TABLE IF EXISTS kasl.file;
DROP TABLE IF EXISTS kasl.exposure_scan_cursor;
DROP TABLE IF EXISTS kasl.exposure_finding_item;
DROP TABLE IF EXISTS kasl.exposure_finding;
DROP TABLE IF EXISTS kasl.exposure_allow_value;
DROP TABLE IF EXISTS kasl.content_tag;
DROP TABLE IF EXISTS kasl.content_purge_hold;
DROP TABLE IF EXISTS kasl.comment_thread;
DROP TABLE IF EXISTS kasl.comment_target_setting;
DROP TABLE IF EXISTS kasl.comment_notice_item;
DROP TABLE IF EXISTS kasl.comment_notice;
DROP TABLE IF EXISTS kasl.comment_member_setting;
DROP TABLE IF EXISTS kasl.comment_member_author;
DROP TABLE IF EXISTS kasl.comment_incident_recipient;
DROP TABLE IF EXISTS kasl.comment_email_code;
DROP TABLE IF EXISTS kasl.comment_delete_token;
DROP TABLE IF EXISTS kasl.comment_block;
DROP TABLE IF EXISTS kasl.comment_banned_word;
DROP TABLE IF EXISTS kasl.comment;
DROP TABLE IF EXISTS kasl.board_post;
DROP TABLE IF EXISTS kasl.board_description;
DROP TABLE IF EXISTS kasl.board_category_name;
DROP TABLE IF EXISTS kasl.board_category;
DROP TABLE IF EXISTS kasl.board;
DROP TABLE IF EXISTS kasl.backup_exclusion;
DROP TABLE IF EXISTS kasl.app_start;
DROP TABLE IF EXISTS kasl.ai_usage;
DROP TABLE IF EXISTS kasl.ai_assistant_stat;
DROP TABLE IF EXISTS kasl.ai_assist;
DROP TABLE IF EXISTS kasl.ai_action_nonce;
DROP TABLE IF EXISTS kasl.admin_user;
DROP TABLE IF EXISTS kasl.admin_token;
DROP TABLE IF EXISTS kasl.admin_role_permission;
DROP TABLE IF EXISTS kasl.admin_role;
DROP TABLE IF EXISTS kasl.admin_recovery_code;
DROP TABLE IF EXISTS kasl.admin_menu_super_admin_only;
DROP TABLE IF EXISTS kasl.admin_login_ip;
DROP TABLE IF EXISTS kasl.admin_credential;
DROP TABLE IF EXISTS kasl.accessibility_mark;
DROP FUNCTION IF EXISTS kasl_audit.verify_seal(p_seq bigint);
DROP FUNCTION IF EXISTS kasl_audit.seal_hash(p_from_id bigint, p_to_id bigint, p_format_version integer);
DROP FUNCTION IF EXISTS kasl_audit.seal(p_lock_timeout_ms integer);
DROP FUNCTION IF EXISTS kasl_audit.purge_review_records(p_kind text, p_retention interval);
DROP FUNCTION IF EXISTS kasl_audit.purge(p_retention interval);
DROP FUNCTION IF EXISTS kasl.board_post_fill_text();
DROP FUNCTION IF EXISTS kasl.backup_exclude(target regclass);
DROP SCHEMA IF EXISTS site;
DROP SCHEMA IF EXISTS kasl_retained;
DROP SCHEMA IF EXISTS kasl_audit;
DROP SCHEMA IF EXISTS kasl;
--
-- Name: kasl; Type: SCHEMA; Schema: -; Owner: migrator
--

CREATE SCHEMA kasl;


ALTER SCHEMA kasl OWNER TO migrator;

--
-- Name: kasl_audit; Type: SCHEMA; Schema: -; Owner: migrator
--

CREATE SCHEMA kasl_audit;


ALTER SCHEMA kasl_audit OWNER TO migrator;

--
-- Name: kasl_retained; Type: SCHEMA; Schema: -; Owner: migrator
--

CREATE SCHEMA kasl_retained;


ALTER SCHEMA kasl_retained OWNER TO migrator;

--
-- Name: site; Type: SCHEMA; Schema: -; Owner: migrator
--

CREATE SCHEMA site;


ALTER SCHEMA site OWNER TO migrator;

--
-- Name: backup_exclude(regclass); Type: FUNCTION; Schema: kasl; Owner: migrator
--

CREATE FUNCTION kasl.backup_exclude(target regclass) RETURNS void
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'pg_temp'
    AS $$
DECLARE
    target_schema text;
    target_table text;
    target_kind "char";
BEGIN
    SELECT n.nspname, c.relname, c.relkind
      INTO target_schema, target_table, target_kind
      FROM pg_catalog.pg_class c
      JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
     WHERE c.oid = target;
    IF target_schema IS NULL OR target_schema NOT IN ('kasl', 'site') OR target_kind NOT IN ('r', 'p') THEN
        RAISE EXCEPTION '덤프에서 뺄 수 있는 것은 kasl·site 스키마의 테이블뿐이다: %', target USING ERRCODE = '22023';
    END IF;
    IF target_schema = 'kasl' AND target_table = 'backup_exclusion' THEN
        RAISE EXCEPTION '덤프에서 빼는 테이블의 목록은 뺄 수 없다' USING ERRCODE = '22023';
    END IF;
    EXECUTE format('REVOKE SELECT ON %I.%I FROM %I', target_schema, target_table, 'backup');
    EXECUTE format('GRANT MAINTAIN ON %I.%I TO %I', target_schema, target_table, 'backup');
    INSERT INTO kasl.backup_exclusion (schema_name, table_name)
    VALUES (target_schema, target_table)
    ON CONFLICT DO NOTHING;
END
$$;


ALTER FUNCTION kasl.backup_exclude(target regclass) OWNER TO migrator;

--
-- Name: board_post_fill_text(); Type: FUNCTION; Schema: kasl; Owner: migrator
--

CREATE FUNCTION kasl.board_post_fill_text() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    NEW.body_text := regexp_replace(replace(replace(replace(replace(regexp_replace(NEW.body, '<[^>]*>', ' ', 'g'),
        '&nbsp;', ' '), '&lt;', '<'), '&gt;', '>'), '&amp;', '&'), '\s+', ' ', 'g');
    RETURN NEW;
END
$$;


ALTER FUNCTION kasl.board_post_fill_text() OWNER TO migrator;

--
-- Name: purge(interval); Type: FUNCTION; Schema: kasl_audit; Owner: migrator
--

CREATE FUNCTION kasl_audit.purge(p_retention interval) RETURNS TABLE(seal_seq bigint, deleted_rows bigint)
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'kasl_audit', 'pg_temp'
    AS $$
DECLARE
    c_min_retention CONSTANT interval := interval '3 years';
    v_now timestamptz := pg_catalog.now();
    v_cutoff timestamptz;
    v_seal record;
    v_deleted bigint;
BEGIN
    IF p_retention IS NULL OR (v_now - p_retention) > (v_now - c_min_retention) THEN
        RAISE EXCEPTION '감사 로그 보관 기간은 %보다 짧을 수 없다: %', c_min_retention, p_retention
            USING ERRCODE = '22023';
    END IF;
    v_cutoff := v_now - p_retention;

    FOR v_seal IN
        SELECT s.seq, s.from_id, s.to_id
          FROM kasl_audit.audit_seal s
         WHERE s.purged_at IS NULL
           AND s.sealed_at < v_cutoff
           AND NOT EXISTS (SELECT FROM kasl_audit.audit_log l
                            WHERE l.id BETWEEN s.from_id AND s.to_id
                              AND l.occurred_at >= v_cutoff)
         ORDER BY s.seq
           FOR UPDATE OF s
    LOOP
        DELETE FROM kasl_audit.audit_log l WHERE l.id BETWEEN v_seal.from_id AND v_seal.to_id;
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        UPDATE kasl_audit.audit_seal s SET purged_at = v_now WHERE s.seq = v_seal.seq;
        seal_seq := v_seal.seq;
        deleted_rows := v_deleted;
        RETURN NEXT;
    END LOOP;
END
$$;


ALTER FUNCTION kasl_audit.purge(p_retention interval) OWNER TO migrator;

--
-- Name: purge_review_records(text, interval); Type: FUNCTION; Schema: kasl_audit; Owner: migrator
--

CREATE FUNCTION kasl_audit.purge_review_records(p_kind text, p_retention interval) RETURNS bigint
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'kasl_audit', 'pg_temp'
    AS $$
DECLARE
    c_floor_three CONSTANT interval := interval '3 years';
    c_floor_one CONSTANT interval := interval '1 year';
    v_floor interval;
    v_now timestamptz := pg_catalog.now();
    v_cutoff timestamptz;
    v_deleted bigint;
    v_total bigint := 0;
BEGIN
    v_floor := CASE p_kind
        WHEN 'ACCOUNT_REVIEW' THEN c_floor_three
        WHEN 'DORMANT_KEEP' THEN c_floor_three
        WHEN 'AUDIT_CHECK' THEN c_floor_three
        WHEN 'ACCESS_REVIEW' THEN c_floor_one
        WHEN 'PLAN_REVIEW' THEN c_floor_one
        WHEN 'MALWARE_SCAN' THEN c_floor_one
        WHEN 'PRIVACY_TRAINING' THEN c_floor_one
        WHEN 'USAGE_NOTICE' THEN c_floor_one
        WHEN 'SCALE_DUTY' THEN c_floor_one
    END;
    IF v_floor IS NULL THEN
        RAISE EXCEPTION '모르는 점검 기록 종류다: %', p_kind
            USING ERRCODE = '22023';
    END IF;
    IF p_retention IS NULL OR (v_now - p_retention) > (v_now - v_floor) THEN
        RAISE EXCEPTION '점검 기록(%) 보관 기간은 %보다 짧을 수 없다: %', p_kind, v_floor, p_retention
            USING ERRCODE = '22023';
    END IF;
    v_cutoff := v_now - p_retention;

    IF p_kind = 'ACCESS_REVIEW' THEN
        DELETE FROM kasl_audit.access_review r WHERE r.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_total = ROW_COUNT;
    ELSIF p_kind = 'ACCOUNT_REVIEW' THEN
        -- 항목 → 점검 순서
        DELETE FROM kasl_audit.account_review_item i
         WHERE i.account_review_id IN (SELECT r.id FROM kasl_audit.account_review r WHERE r.recorded_at < v_cutoff);
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;

        DELETE FROM kasl_audit.account_review r WHERE r.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;
    ELSIF p_kind = 'PLAN_REVIEW' THEN
        -- 조치 기록과 항목은 점검 기록의 recorded_at으로 센다(따로 세지 않는다). 조치 기록 → 항목 → 점검 순서
        DELETE FROM kasl_audit.plan_review_action a
         WHERE a.plan_review_item_id IN (
             SELECT i.id FROM kasl_audit.plan_review_item i
               JOIN kasl_audit.plan_review r ON r.id = i.plan_review_id
              WHERE r.recorded_at < v_cutoff);
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;

        DELETE FROM kasl_audit.plan_review_item i
         WHERE i.plan_review_id IN (SELECT r.id FROM kasl_audit.plan_review r WHERE r.recorded_at < v_cutoff);
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;

        DELETE FROM kasl_audit.plan_review r WHERE r.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;
    ELSIF p_kind = 'DORMANT_KEEP' THEN
        DELETE FROM kasl_audit.dormant_account_keep k WHERE k.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_total = ROW_COUNT;
    ELSIF p_kind = 'MALWARE_SCAN' THEN
        DELETE FROM kasl_audit.malware_scan_log m WHERE m.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_total = ROW_COUNT;
    ELSIF p_kind = 'PRIVACY_TRAINING' THEN
        -- 교육받은 사람 → 교육 순서
        DELETE FROM kasl_audit.privacy_training_attendee a
         WHERE a.privacy_training_id IN (SELECT t.id FROM kasl_audit.privacy_training t WHERE t.recorded_at < v_cutoff);
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;

        DELETE FROM kasl_audit.privacy_training t WHERE t.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;
    ELSIF p_kind = 'AUDIT_CHECK' THEN
        DELETE FROM kasl_audit.audit_check c WHERE c.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_total = ROW_COUNT;
    ELSIF p_kind = 'USAGE_NOTICE' THEN
        DELETE FROM kasl.mail_batch b
         WHERE b.id IN (SELECT u.mail_batch_id FROM kasl_audit.usage_notice u WHERE u.recorded_at < v_cutoff);

        DELETE FROM kasl_audit.usage_notice u WHERE u.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;

        DELETE FROM kasl_audit.usage_notice_target t WHERE t.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_deleted = ROW_COUNT;
        v_total := v_total + v_deleted;
    ELSIF p_kind = 'SCALE_DUTY' THEN
        DELETE FROM kasl_audit.scale_duty_check c WHERE c.recorded_at < v_cutoff;
        GET DIAGNOSTICS v_total = ROW_COUNT;
    END IF;

    RETURN v_total;
END
$$;


ALTER FUNCTION kasl_audit.purge_review_records(p_kind text, p_retention interval) OWNER TO migrator;

--
-- Name: seal(integer); Type: FUNCTION; Schema: kasl_audit; Owner: migrator
--

CREATE FUNCTION kasl_audit.seal(p_lock_timeout_ms integer DEFAULT 5000) RETURNS bigint
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'kasl_audit', 'pg_temp'
    SET lock_timeout TO '5s'
    AS $$
DECLARE
    v_timeout integer := GREATEST(100, LEAST(60000, COALESCE(p_lock_timeout_ms, 5000)));
    v_from bigint;
    v_to bigint;
    v_count bigint;
    v_hash bytea;
    v_seq bigint;
BEGIN
    PERFORM pg_catalog.set_config('lock_timeout', v_timeout::text, true);
    -- 봉인끼리 겹치지 않게 봉인 테이블을 먼저 잠근다.
    LOCK TABLE kasl_audit.audit_seal IN EXCLUSIVE MODE;
    LOCK TABLE kasl_audit.audit_log IN EXCLUSIVE MODE;

    SELECT COALESCE(pg_catalog.max(s.to_id), 0) + 1 INTO v_from FROM kasl_audit.audit_seal s;
    SELECT pg_catalog.max(l.id) INTO v_to FROM kasl_audit.audit_log l;
    IF v_to IS NULL OR v_to < v_from THEN
        RETURN NULL;
    END IF;

    SELECT h.cnt, h.digest INTO v_count, v_hash FROM kasl_audit.seal_hash(v_from, v_to, 1) h;
    IF v_count = 0 THEN
        RETURN NULL;
    END IF;

    INSERT INTO kasl_audit.audit_seal (from_id, to_id, row_count, hash, format_version)
    VALUES (v_from, v_to, v_count, v_hash, 1)
    RETURNING seq INTO v_seq;
    RETURN v_seq;
END
$$;


ALTER FUNCTION kasl_audit.seal(p_lock_timeout_ms integer) OWNER TO migrator;

--
-- Name: seal_hash(bigint, bigint, integer); Type: FUNCTION; Schema: kasl_audit; Owner: migrator
--

CREATE FUNCTION kasl_audit.seal_hash(p_from_id bigint, p_to_id bigint, p_format_version integer) RETURNS TABLE(cnt bigint, digest bytea)
    LANGUAGE plpgsql
    SET search_path TO 'pg_catalog', 'kasl_audit', 'pg_temp'
    AS $$
DECLARE
    v_line text;
    v_hash bytea := ''::bytea;
    v_count bigint := 0;
BEGIN
    IF p_format_version <> 1 THEN
        RAISE EXCEPTION '모르는 봉인 형식 버전: %', p_format_version USING ERRCODE = '22023';
    END IF;
    FOR v_line IN
        SELECT pg_catalog.jsonb_build_array(
                   l.id,
                   pg_catalog.to_char(l.occurred_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
                   l.actor_type,
                   l.actor_id,
                   l.actor_name,
                   l.channel,
                   l.action,
                   l.target_type,
                   l.target_id,
                   l.target_label,
                   l.subject_ref,
                   l.detail,
                   pg_catalog.host(l.ip) || '/' || pg_catalog.masklen(l.ip),
                   l.user_agent)::text
          FROM kasl_audit.audit_log l
         WHERE l.id BETWEEN p_from_id AND p_to_id
         ORDER BY l.id
    LOOP
        v_hash := pg_catalog.sha256(v_hash || pg_catalog.sha256(pg_catalog.convert_to(v_line, 'UTF8')));
        v_count := v_count + 1;
    END LOOP;
    cnt := v_count;
    digest := v_hash;
    RETURN NEXT;
END
$$;


ALTER FUNCTION kasl_audit.seal_hash(p_from_id bigint, p_to_id bigint, p_format_version integer) OWNER TO migrator;

--
-- Name: verify_seal(bigint); Type: FUNCTION; Schema: kasl_audit; Owner: migrator
--

CREATE FUNCTION kasl_audit.verify_seal(p_seq bigint) RETURNS text
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'pg_catalog', 'kasl_audit', 'pg_temp'
    AS $$
DECLARE
    v_seal kasl_audit.audit_seal%ROWTYPE;
    v_count bigint;
    v_hash bytea;
BEGIN
    SELECT s.* INTO v_seal FROM kasl_audit.audit_seal s WHERE s.seq = p_seq FOR SHARE;
    IF NOT FOUND THEN
        RETURN 'NOT_FOUND';
    END IF;
    IF v_seal.purged_at IS NOT NULL THEN
        RETURN 'PURGED';
    END IF;
    SELECT h.cnt, h.digest INTO v_count, v_hash
      FROM kasl_audit.seal_hash(v_seal.from_id, v_seal.to_id, v_seal.format_version) h;
    IF v_count = v_seal.row_count AND v_hash = v_seal.hash THEN
        RETURN 'OK';
    END IF;
    RETURN 'MISMATCH';
END
$$;


ALTER FUNCTION kasl_audit.verify_seal(p_seq bigint) OWNER TO migrator;

SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: accessibility_mark; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.accessibility_mark (
    id bigint NOT NULL,
    certifier text NOT NULL,
    certified_on date NOT NULL,
    expires_on date NOT NULL,
    scope text NOT NULL,
    updated_by bigint,
    updated_by_name text NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT accessibility_mark_certifier_ck CHECK (((char_length(certifier) >= 1) AND (char_length(certifier) <= 100))),
    CONSTRAINT accessibility_mark_period_ck CHECK ((certified_on < expires_on)),
    CONSTRAINT accessibility_mark_scope_ck CHECK (((char_length(scope) >= 1) AND (char_length(scope) <= 300)))
);


ALTER TABLE kasl.accessibility_mark OWNER TO migrator;

--
-- Name: accessibility_mark_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.accessibility_mark ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.accessibility_mark_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: admin_credential; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.admin_credential (
    id bigint NOT NULL,
    admin_user_id bigint NOT NULL,
    type text DEFAULT 'PASSKEY'::text NOT NULL,
    credential_id bytea NOT NULL,
    public_key bytea NOT NULL,
    aaguid bytea NOT NULL,
    sign_count bigint NOT NULL,
    uv_initialized boolean NOT NULL,
    backup_eligible boolean NOT NULL,
    backup_state boolean NOT NULL,
    name text NOT NULL,
    suspended_at timestamp with time zone,
    last_used_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    CONSTRAINT admin_credential_sign_count_ck CHECK ((sign_count >= 0)),
    CONSTRAINT admin_credential_type_ck CHECK ((type = 'PASSKEY'::text))
);


ALTER TABLE kasl.admin_credential OWNER TO migrator;

--
-- Name: admin_credential_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.admin_credential ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.admin_credential_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: admin_login_ip; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.admin_login_ip (
    admin_user_id bigint NOT NULL,
    ip_key text NOT NULL,
    first_seen_at timestamp with time zone NOT NULL,
    last_seen_at timestamp with time zone NOT NULL
);


ALTER TABLE kasl.admin_login_ip OWNER TO migrator;

--
-- Name: admin_menu_super_admin_only; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.admin_menu_super_admin_only (
    menu_key text NOT NULL,
    marked_at timestamp with time zone NOT NULL,
    CONSTRAINT admin_menu_super_admin_only_key_ck CHECK (((char_length(menu_key) >= 1) AND (char_length(menu_key) <= 100)))
);


ALTER TABLE kasl.admin_menu_super_admin_only OWNER TO migrator;

--
-- Name: admin_recovery_code; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.admin_recovery_code (
    id bigint NOT NULL,
    admin_user_id bigint NOT NULL,
    code_sealed text NOT NULL,
    batch_id uuid NOT NULL,
    used_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL
);


ALTER TABLE kasl.admin_recovery_code OWNER TO migrator;

--
-- Name: admin_recovery_code_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.admin_recovery_code ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.admin_recovery_code_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: admin_role; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.admin_role (
    id bigint NOT NULL,
    name text NOT NULL,
    description text,
    system boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL
);


ALTER TABLE kasl.admin_role OWNER TO migrator;

--
-- Name: admin_role_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.admin_role ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.admin_role_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: admin_role_permission; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.admin_role_permission (
    id bigint NOT NULL,
    admin_role_id bigint NOT NULL,
    menu_key text NOT NULL,
    action text NOT NULL,
    CONSTRAINT admin_role_permission_action_ck CHECK ((action = ANY (ARRAY['VIEW'::text, 'CREATE'::text, 'UPDATE'::text, 'DELETE'::text, 'EXPORT'::text])))
);


ALTER TABLE kasl.admin_role_permission OWNER TO migrator;

--
-- Name: admin_role_permission_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.admin_role_permission ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.admin_role_permission_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: admin_token; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.admin_token (
    id bigint NOT NULL,
    admin_user_id bigint NOT NULL,
    kind text NOT NULL,
    token_hash bytea NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    used_at timestamp with time zone,
    revoked_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    recovery_code_id bigint,
    CONSTRAINT admin_token_kind_ck CHECK ((kind = ANY (ARRAY['INVITE'::text, 'RESET'::text, 'ADD_DEVICE'::text, 'EMAIL_VERIFY'::text, 'RECOVERY_CONFIRM'::text])))
);


ALTER TABLE kasl.admin_token OWNER TO migrator;

--
-- Name: admin_token_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.admin_token ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.admin_token_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: admin_user; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.admin_user (
    id bigint NOT NULL,
    webauthn_user_handle bytea NOT NULL,
    username text NOT NULL,
    display_name text NOT NULL,
    email text,
    email_verified_at timestamp with time zone,
    admin_role_id bigint NOT NULL,
    status text NOT NULL,
    failed_login_count integer DEFAULT 0 NOT NULL,
    locked_until timestamp with time zone,
    expires_on date,
    last_login_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    pending_email text,
    link_mail_status text,
    CONSTRAINT admin_user_failed_login_count_ck CHECK ((failed_login_count >= 0)),
    CONSTRAINT admin_user_link_mail_status_ck CHECK ((link_mail_status = ANY (ARRAY['SENDING'::text, 'SENT'::text, 'FAILED'::text]))),
    CONSTRAINT admin_user_status_ck CHECK ((status = ANY (ARRAY['PENDING'::text, 'ACTIVE'::text, 'DISABLED'::text]))),
    CONSTRAINT admin_user_username_ck CHECK ((username = lower(username)))
);


ALTER TABLE kasl.admin_user OWNER TO migrator;

--
-- Name: admin_user_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.admin_user ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.admin_user_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: ai_action_nonce; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.ai_action_nonce (
    nonce text NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    CONSTRAINT ai_action_nonce_ck CHECK (((length(nonce) >= 16) AND (length(nonce) <= 64)))
);


ALTER TABLE kasl.ai_action_nonce OWNER TO migrator;

--
-- Name: ai_assist; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.ai_assist (
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    kind text NOT NULL,
    marked_at timestamp with time zone NOT NULL,
    CONSTRAINT ai_assist_kind_ck CHECK ((kind = ANY (ARRAY['WRITING'::text, 'TRANSLATION'::text])))
);


ALTER TABLE kasl.ai_assist OWNER TO migrator;

--
-- Name: ai_assistant_stat; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.ai_assistant_stat (
    day date NOT NULL,
    profile text NOT NULL,
    event text NOT NULL,
    hits bigint DEFAULT 0 NOT NULL,
    CONSTRAINT ai_assistant_stat_hits_ck CHECK ((hits >= 0)),
    CONSTRAINT ai_assistant_stat_profile_ck CHECK ((profile = ANY (ARRAY['ADMIN_ASSISTANT'::text, 'VISITOR_ASSISTANT'::text])))
);


ALTER TABLE kasl.ai_assistant_stat OWNER TO migrator;

--
-- Name: ai_usage; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.ai_usage (
    id bigint NOT NULL,
    started_at timestamp with time zone NOT NULL,
    finished_at timestamp with time zone,
    task text NOT NULL,
    prompt_version text NOT NULL,
    provider text NOT NULL,
    model text NOT NULL,
    actor_id bigint,
    status text NOT NULL,
    input_tokens bigint DEFAULT 0 NOT NULL,
    output_tokens bigint DEFAULT 0 NOT NULL,
    profile text DEFAULT 'TASK'::text NOT NULL,
    continuation boolean DEFAULT false NOT NULL,
    failure text,
    CONSTRAINT ai_usage_profile_ck CHECK ((profile = ANY (ARRAY['TASK'::text, 'ADMIN_ASSISTANT'::text, 'VISITOR_ASSISTANT'::text]))),
    CONSTRAINT ai_usage_status_ck CHECK ((status = ANY (ARRAY['PENDING'::text, 'OK'::text, 'REFUSED'::text, 'INVALID'::text, 'FAILED'::text]))),
    CONSTRAINT ai_usage_tokens_ck CHECK (((input_tokens >= 0) AND (output_tokens >= 0)))
);


ALTER TABLE kasl.ai_usage OWNER TO migrator;

--
-- Name: ai_usage_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.ai_usage ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.ai_usage_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: app_start; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.app_start (
    id boolean DEFAULT true NOT NULL,
    started_at timestamp with time zone NOT NULL,
    CONSTRAINT app_start_single_ck CHECK (id)
);


ALTER TABLE kasl.app_start OWNER TO migrator;

--
-- Name: backup_exclusion; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.backup_exclusion (
    schema_name text NOT NULL,
    table_name text NOT NULL,
    CONSTRAINT backup_exclusion_schema_ck CHECK ((schema_name = ANY (ARRAY['kasl'::text, 'site'::text])))
);


ALTER TABLE kasl.backup_exclusion OWNER TO migrator;

--
-- Name: board; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.board (
    id bigint NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    slug text NOT NULL,
    description text NOT NULL,
    CONSTRAINT board_slug_ck CHECK ((slug ~ '^[a-z][a-z0-9-]{0,49}$'::text))
);


ALTER TABLE kasl.board OWNER TO migrator;

--
-- Name: board_category; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.board_category (
    id bigint NOT NULL,
    board_id bigint NOT NULL,
    name text NOT NULL,
    sort_order integer NOT NULL
);


ALTER TABLE kasl.board_category OWNER TO migrator;

--
-- Name: board_category_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.board_category ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.board_category_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: board_category_name; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.board_category_name (
    category_id bigint NOT NULL,
    locale text NOT NULL,
    name text NOT NULL
);


ALTER TABLE kasl.board_category_name OWNER TO migrator;

--
-- Name: board_description; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.board_description (
    board_id bigint NOT NULL,
    locale text NOT NULL,
    description text NOT NULL
);


ALTER TABLE kasl.board_description OWNER TO migrator;

--
-- Name: board_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.board ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.board_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: board_post; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.board_post (
    id bigint NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    status text NOT NULL,
    published_at timestamp with time zone,
    scheduled_at timestamp with time zone,
    locale text NOT NULL,
    translation_group_id uuid,
    deleted_at timestamp with time zone,
    deleted_by bigint,
    board_id bigint NOT NULL,
    category_id bigint,
    title text NOT NULL,
    body text NOT NULL,
    html_sanitizer_version integer NOT NULL,
    pinned boolean NOT NULL,
    body_text text,
    CONSTRAINT board_post_body_text_ck CHECK ((body_text IS NOT NULL)),
    CONSTRAINT board_post_status_ck CHECK ((status = ANY (ARRAY['DRAFT'::text, 'SCHEDULED'::text, 'PUBLISHED'::text, 'HIDDEN'::text])))
);


ALTER TABLE kasl.board_post OWNER TO migrator;

--
-- Name: board_post_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.board_post ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.board_post_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: comment; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.comment (
    id bigint NOT NULL,
    thread_id bigint CONSTRAINT comment_thread_id_not_null1 NOT NULL,
    parent_id bigint,
    depth integer NOT NULL,
    parent_depth integer GENERATED ALWAYS AS (
CASE
    WHEN (parent_id IS NULL) THEN NULL::integer
    ELSE 0
END) STORED,
    author_kind text NOT NULL,
    nickname text,
    password_hash text,
    password_failed_count integer DEFAULT 0 NOT NULL,
    password_locked_until timestamp with time zone,
    guest_email text,
    ip_hash text,
    body text,
    status text NOT NULL,
    report_blocked boolean DEFAULT false NOT NULL,
    report_removed boolean DEFAULT false NOT NULL,
    author_hidden boolean DEFAULT false NOT NULL,
    detached boolean DEFAULT false NOT NULL,
    flag_reasons text[],
    flag_word text,
    created_at timestamp with time zone NOT NULL,
    edited_at timestamp with time zone,
    status_changed_at timestamp with time zone NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    body_version bigint DEFAULT 0 NOT NULL,
    delete_held_at timestamp with time zone,
    delete_held_by_author boolean DEFAULT false NOT NULL,
    reply_notice boolean DEFAULT false NOT NULL,
    hide_notified boolean DEFAULT false NOT NULL,
    noticed boolean DEFAULT false NOT NULL,
    CONSTRAINT comment_author_kind_ck CHECK ((author_kind = ANY (ARRAY['GUEST'::text, 'MEMBER'::text, 'ADMIN'::text]))),
    CONSTRAINT comment_body_ck CHECK (((status = 'DELETED'::text) OR ((body IS NOT NULL) AND ((char_length(body) >= 1) AND (char_length(body) <= 3000))))),
    CONSTRAINT comment_delete_held_ck CHECK (((delete_held_at IS NULL) OR ((status = 'DELETED'::text) AND (password_hash IS NULL)))),
    CONSTRAINT comment_deleted_ck CHECK (((status <> 'DELETED'::text) OR (delete_held_at IS NOT NULL) OR ((body IS NULL) AND (nickname IS NULL) AND (password_hash IS NULL) AND (guest_email IS NULL) AND (ip_hash IS NULL)))),
    CONSTRAINT comment_depth_ck CHECK (((depth = ANY (ARRAY[0, 1])) AND ((parent_id IS NULL) = (depth = 0)))),
    CONSTRAINT comment_flag_word_ck CHECK (((flag_word IS NULL) OR (char_length(flag_word) <= 50))),
    CONSTRAINT comment_guest_ck CHECK (((status = 'DELETED'::text) OR ((author_kind = 'GUEST'::text) = ((nickname IS NOT NULL) AND (password_hash IS NOT NULL))))),
    CONSTRAINT comment_nickname_ck CHECK (((nickname IS NULL) OR ((char_length(nickname) >= 1) AND (char_length(nickname) <= 20)))),
    CONSTRAINT comment_not_guest_ck CHECK (((author_kind = 'GUEST'::text) OR ((nickname IS NULL) AND (password_hash IS NULL) AND (guest_email IS NULL)))),
    CONSTRAINT comment_reply_notice_ck CHECK (((NOT reply_notice) OR ((depth = 0) AND (status <> 'DELETED'::text) AND (author_kind <> 'ADMIN'::text) AND ((author_kind <> 'GUEST'::text) OR (guest_email IS NOT NULL))))),
    CONSTRAINT comment_status_ck CHECK ((status = ANY (ARRAY['PENDING'::text, 'PUBLISHED'::text, 'HIDDEN'::text, 'DELETED'::text])))
);


ALTER TABLE kasl.comment OWNER TO migrator;

--
-- Name: comment_banned_word; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.comment_banned_word (
    id bigint NOT NULL,
    word text NOT NULL,
    created_by bigint,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT comment_banned_word_ck CHECK (((char_length(word) >= 1) AND (char_length(word) <= 50)))
);


ALTER TABLE kasl.comment_banned_word OWNER TO migrator;

--
-- Name: comment_banned_word_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.comment_banned_word ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.comment_banned_word_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: comment_block; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.comment_block (
    id bigint NOT NULL,
    ip_hash text NOT NULL,
    until timestamp with time zone NOT NULL,
    reason text,
    created_by bigint,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT comment_block_reason_ck CHECK (((reason IS NULL) OR (char_length(reason) <= 200)))
);


ALTER TABLE kasl.comment_block OWNER TO migrator;

--
-- Name: comment_block_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.comment_block ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.comment_block_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: comment_delete_token; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.comment_delete_token (
    id bigint NOT NULL,
    comment_id bigint NOT NULL,
    token_hash text NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    created_at timestamp with time zone NOT NULL
);


ALTER TABLE kasl.comment_delete_token OWNER TO migrator;

--
-- Name: comment_delete_token_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.comment_delete_token ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.comment_delete_token_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: comment_email_code; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.comment_email_code (
    id bigint NOT NULL,
    binding_hash text NOT NULL,
    address_key text NOT NULL,
    code_hash text NOT NULL,
    attempts integer DEFAULT 0 NOT NULL,
    extensions integer DEFAULT 0 NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    created_at timestamp with time zone NOT NULL,
    verified_until timestamp with time zone,
    CONSTRAINT comment_email_code_attempts_ck CHECK (((attempts >= 0) AND (attempts <= 5))),
    CONSTRAINT comment_email_code_extensions_ck CHECK (((extensions >= 0) AND (extensions <= 10)))
);


ALTER TABLE kasl.comment_email_code OWNER TO migrator;

--
-- Name: comment_email_code_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.comment_email_code ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.comment_email_code_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: comment_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.comment ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.comment_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: comment_incident_recipient; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.comment_incident_recipient (
    id bigint NOT NULL,
    notice_id bigint NOT NULL,
    comment_id bigint NOT NULL
);


ALTER TABLE kasl.comment_incident_recipient OWNER TO migrator;

--
-- Name: comment_incident_recipient_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.comment_incident_recipient ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.comment_incident_recipient_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: comment_member_author; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.comment_member_author (
    comment_id bigint NOT NULL,
    member_id bigint NOT NULL
);


ALTER TABLE kasl.comment_member_author OWNER TO migrator;

--
-- Name: comment_member_setting; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.comment_member_setting (
    member_id bigint NOT NULL,
    notice boolean NOT NULL,
    updated_at timestamp with time zone NOT NULL
);


ALTER TABLE kasl.comment_member_setting OWNER TO migrator;

--
-- Name: comment_notice; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.comment_notice (
    id bigint NOT NULL,
    kind text NOT NULL,
    thread_id bigint NOT NULL,
    parent_id bigint,
    first_at timestamp with time zone NOT NULL,
    sent_at timestamp with time zone,
    skipped boolean DEFAULT false NOT NULL,
    recipient_key text,
    CONSTRAINT comment_notice_kind_ck CHECK (((kind = ANY (ARRAY['REPLY'::text, 'POST'::text])) AND ((kind = 'REPLY'::text) = (parent_id IS NOT NULL))))
);


ALTER TABLE kasl.comment_notice OWNER TO migrator;

--
-- Name: comment_notice_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.comment_notice ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.comment_notice_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: comment_notice_item; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.comment_notice_item (
    comment_id bigint NOT NULL,
    notice_id bigint NOT NULL
);


ALTER TABLE kasl.comment_notice_item OWNER TO migrator;

--
-- Name: comment_target_setting; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.comment_target_setting (
    owner_type text NOT NULL,
    scope text NOT NULL,
    audience text NOT NULL,
    member_review text NOT NULL,
    guest_review text NOT NULL,
    updated_by bigint,
    updated_at timestamp with time zone NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT comment_target_setting_audience_ck CHECK ((audience = ANY (ARRAY['OFF'::text, 'MEMBERS'::text, 'GUESTS'::text, 'BOTH'::text]))),
    CONSTRAINT comment_target_setting_review_ck CHECK (((member_review = ANY (ARRAY['IMMEDIATE'::text, 'APPROVAL'::text])) AND (guest_review = ANY (ARRAY['IMMEDIATE'::text, 'APPROVAL'::text]))))
);


ALTER TABLE kasl.comment_target_setting OWNER TO migrator;

--
-- Name: comment_thread; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.comment_thread (
    id bigint NOT NULL,
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    public_count integer DEFAULT 0 NOT NULL,
    closed_at timestamp with time zone,
    closed_by bigint,
    closed_mode text,
    closed_reason text,
    created_at timestamp with time zone NOT NULL,
    owner_purged_at timestamp with time zone,
    owner_path text,
    author_notice boolean DEFAULT true NOT NULL,
    CONSTRAINT comment_thread_closed_ck CHECK ((((closed_at IS NULL) = (closed_mode IS NULL)) AND ((closed_at IS NULL) = (closed_reason IS NULL)))),
    CONSTRAINT comment_thread_closed_mode_ck CHECK ((closed_mode = ANY (ARRAY['NEW_ONLY'::text, 'HIDE_ALL'::text]))),
    CONSTRAINT comment_thread_closed_reason_ck CHECK (((char_length(closed_reason) >= 1) AND (char_length(closed_reason) <= 500))),
    CONSTRAINT comment_thread_count_ck CHECK ((public_count >= 0)),
    CONSTRAINT comment_thread_owner_path_ck CHECK (((char_length(owner_path) >= 1) AND (char_length(owner_path) <= 2000)))
);


ALTER TABLE kasl.comment_thread OWNER TO migrator;

--
-- Name: comment_thread_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.comment_thread ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.comment_thread_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: content_purge_hold; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.content_purge_hold (
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    held_at timestamp with time zone NOT NULL,
    cause text DEFAULT 'SYSTEM'::text NOT NULL,
    CONSTRAINT content_purge_hold_cause_ck CHECK ((cause = ANY (ARRAY['AUTHOR'::text, 'ADMIN'::text, 'SYSTEM'::text, 'REPLAY'::text])))
);


ALTER TABLE kasl.content_purge_hold OWNER TO migrator;

--
-- Name: content_tag; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.content_tag (
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    locale text NOT NULL,
    tag_key text NOT NULL,
    name text NOT NULL,
    "position" integer NOT NULL,
    CONSTRAINT content_tag_key_ck CHECK (((char_length(tag_key) >= 1) AND (char_length(tag_key) <= 60))),
    CONSTRAINT content_tag_name_ck CHECK (((char_length(name) >= 1) AND (char_length(name) <= 30))),
    CONSTRAINT content_tag_position_ck CHECK (("position" >= 0))
);


ALTER TABLE kasl.content_tag OWNER TO migrator;

--
-- Name: exposure_allow_value; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.exposure_allow_value (
    id bigint NOT NULL,
    value_sealed text NOT NULL,
    display text NOT NULL,
    description text NOT NULL,
    created_by bigint NOT NULL,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT exposure_allow_value_description_ck CHECK (((char_length(description) >= 1) AND (char_length(description) <= 200))),
    CONSTRAINT exposure_allow_value_display_ck CHECK (((char_length(display) >= 1) AND (char_length(display) <= 254))),
    CONSTRAINT exposure_allow_value_sealed_ck CHECK (((char_length(value_sealed) >= 1) AND (char_length(value_sealed) <= 2000)))
);


ALTER TABLE kasl.exposure_allow_value OWNER TO migrator;

--
-- Name: exposure_allow_value_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.exposure_allow_value ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.exposure_allow_value_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: exposure_finding; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.exposure_finding (
    id bigint NOT NULL,
    target_type text NOT NULL,
    target_id bigint NOT NULL,
    label text,
    top_grade text NOT NULL,
    listed boolean NOT NULL,
    content_hash text NOT NULL,
    status text NOT NULL,
    origin text NOT NULL,
    first_found_at timestamp with time zone NOT NULL,
    checked_at timestamp with time zone NOT NULL,
    handled_by bigint,
    handled_by_name text,
    handled_at timestamp with time zone,
    note text,
    hidden_state text,
    version bigint DEFAULT 0 NOT NULL,
    author_edited_at timestamp with time zone,
    recheck jsonb,
    overdue_recorded_at timestamp with time zone,
    CONSTRAINT exposure_finding_author_edit_ck CHECK ((((status = 'AUTHOR_EDITED'::text) = (author_edited_at IS NOT NULL)) AND ((recheck IS NULL) OR (jsonb_typeof(recheck) = 'array'::text)))),
    CONSTRAINT exposure_finding_grade_ck CHECK ((top_grade = ANY (ARRAY['CERTAIN'::text, 'SUSPECT'::text]))),
    CONSTRAINT exposure_finding_handled_ck CHECK (((status = 'OPEN'::text) = (handled_at IS NULL))),
    CONSTRAINT exposure_finding_hidden_state_ck CHECK ((char_length(hidden_state) <= 50)),
    CONSTRAINT exposure_finding_hide_deadline_ck CHECK (
CASE
    WHEN (status = ANY (ARRAY['HIDDEN'::text, 'AUTHOR_EDITED'::text])) THEN (handled_at IS NOT NULL)
    ELSE (overdue_recorded_at IS NULL)
END),
    CONSTRAINT exposure_finding_label_ck CHECK ((char_length(label) <= 200)),
    CONSTRAINT exposure_finding_note_ck CHECK ((char_length(note) <= 500)),
    CONSTRAINT exposure_finding_origin_ck CHECK ((origin = ANY (ARRAY['SCAN'::text, 'WRITE_CONFIRM'::text]))),
    CONSTRAINT exposure_finding_status_ck CHECK ((status = ANY (ARRAY['OPEN'::text, 'HIDDEN'::text, 'DISMISSED'::text, 'AUTHOR_EDITED'::text]))),
    CONSTRAINT exposure_finding_type_ck CHECK (((char_length(target_type) >= 1) AND (char_length(target_type) <= 50)))
);


ALTER TABLE kasl.exposure_finding OWNER TO migrator;

--
-- Name: exposure_finding_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.exposure_finding ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.exposure_finding_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: exposure_finding_item; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.exposure_finding_item (
    finding_id bigint NOT NULL,
    field text NOT NULL,
    kind text NOT NULL,
    grade text NOT NULL,
    item_count integer NOT NULL,
    listed boolean NOT NULL,
    CONSTRAINT exposure_finding_item_count_ck CHECK ((item_count > 0)),
    CONSTRAINT exposure_finding_item_field_ck CHECK (((char_length(field) >= 1) AND (char_length(field) <= 100))),
    CONSTRAINT exposure_finding_item_grade_ck CHECK ((grade = ANY (ARRAY['CERTAIN'::text, 'SUSPECT'::text]))),
    CONSTRAINT exposure_finding_item_kind_ck CHECK ((kind = ANY (ARRAY['RESIDENT_NUMBER'::text, 'FOREIGNER_NUMBER'::text, 'PASSPORT_NUMBER'::text, 'DRIVER_LICENSE'::text, 'CARD_NUMBER'::text, 'ACCOUNT_NUMBER'::text, 'PHONE'::text, 'EMAIL'::text])))
);


ALTER TABLE kasl.exposure_finding_item OWNER TO migrator;

--
-- Name: exposure_scan_cursor; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.exposure_scan_cursor (
    target_type text NOT NULL,
    last_id bigint NOT NULL,
    rules_version integer NOT NULL,
    pass_started_at timestamp with time zone NOT NULL,
    last_pass_finished_at timestamp with time zone,
    failed_at timestamp with time zone,
    CONSTRAINT exposure_scan_cursor_type_ck CHECK (((char_length(target_type) >= 1) AND (char_length(target_type) <= 50)))
);


ALTER TABLE kasl.exposure_scan_cursor OWNER TO migrator;

--
-- Name: file; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.file (
    id bigint NOT NULL,
    public_id text NOT NULL,
    kind text NOT NULL,
    storage_key text NOT NULL,
    original_name text NOT NULL,
    content_type text NOT NULL,
    size_bytes bigint NOT NULL,
    sha256 text NOT NULL,
    width integer,
    height integer,
    default_alt text,
    visibility text DEFAULT 'PRIVATE'::text NOT NULL,
    quarantined_at timestamp with time zone,
    quarantine_signature text,
    uploaded_by bigint,
    created_at timestamp with time zone NOT NULL,
    slot text,
    quarantine_reason text,
    CONSTRAINT file_kind_ck CHECK ((kind = ANY (ARRAY['IMAGE'::text, 'DOCUMENT'::text]))),
    CONSTRAINT file_public_id_ck CHECK ((public_id ~ '^[A-Za-z0-9_-]{1,64}$'::text)),
    CONSTRAINT file_quarantine_private_ck CHECK (((quarantined_at IS NULL) OR (visibility = 'PRIVATE'::text))),
    CONSTRAINT file_quarantine_reason_ck CHECK ((quarantine_reason = 'ILLEGAL_COPY'::text)),
    CONSTRAINT file_size_ck CHECK ((size_bytes >= 0)),
    CONSTRAINT file_slot_ck CHECK (((slot IS NULL) OR (slot ~ '^[a-z][a-z0-9-]{0,39}$'::text))),
    CONSTRAINT file_visibility_ck CHECK ((visibility = ANY (ARRAY['PUBLIC'::text, 'PRIVATE'::text])))
);


ALTER TABLE kasl.file OWNER TO migrator;

--
-- Name: file_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.file ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.file_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: file_link; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.file_link (
    id bigint NOT NULL,
    file_id bigint NOT NULL,
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    role text NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    focal_x numeric(4,3),
    focal_y numeric(4,3),
    alt_text text,
    alt_state text,
    long_description text,
    owner_visibility text DEFAULT 'PRIVATE'::text NOT NULL,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT file_link_alt_state_ck CHECK ((alt_state = ANY (ARRAY['DESCRIBED'::text, 'DECORATIVE'::text, 'REQUESTED'::text]))),
    CONSTRAINT file_link_focal_ck CHECK ((((focal_x IS NULL) AND (focal_y IS NULL)) OR (((focal_x >= (0)::numeric) AND (focal_x <= (1)::numeric)) AND ((focal_y >= (0)::numeric) AND (focal_y <= (1)::numeric))))),
    CONSTRAINT file_link_owner_visibility_ck CHECK ((owner_visibility = ANY (ARRAY['PRIVATE'::text, 'MEMBER'::text, 'PUBLIC'::text])))
);


ALTER TABLE kasl.file_link OWNER TO migrator;

--
-- Name: file_link_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.file_link ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.file_link_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: file_og_job; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.file_og_job (
    id bigint NOT NULL,
    file_id bigint NOT NULL,
    variant_name text NOT NULL,
    focal_x numeric(4,3) NOT NULL,
    focal_y numeric(4,3) NOT NULL,
    status text DEFAULT 'PENDING'::text NOT NULL,
    attempts integer DEFAULT 0 NOT NULL,
    last_error text,
    next_attempt_at timestamp with time zone NOT NULL,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT file_og_job_attempts_ck CHECK ((attempts >= 0)),
    CONSTRAINT file_og_job_focal_ck CHECK ((((focal_x >= (0)::numeric) AND (focal_x <= (1)::numeric)) AND ((focal_y >= (0)::numeric) AND (focal_y <= (1)::numeric)))),
    CONSTRAINT file_og_job_status_ck CHECK ((status = ANY (ARRAY['PENDING'::text, 'FAILED'::text])))
);


ALTER TABLE kasl.file_og_job OWNER TO migrator;

--
-- Name: file_og_job_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.file_og_job ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.file_og_job_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: file_owner; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.file_owner (
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    visibility text NOT NULL,
    CONSTRAINT file_owner_visibility_ck CHECK ((visibility = ANY (ARRAY['PRIVATE'::text, 'MEMBER'::text, 'PUBLIC'::text])))
);


ALTER TABLE kasl.file_owner OWNER TO migrator;

--
-- Name: file_purge_job; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.file_purge_job (
    id bigint NOT NULL,
    storage_key text NOT NULL,
    delete_object boolean NOT NULL,
    purge_cache boolean NOT NULL,
    attempts integer DEFAULT 0 NOT NULL,
    last_error text,
    next_attempt_at timestamp with time zone NOT NULL,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT file_purge_job_attempts_ck CHECK ((attempts >= 0))
);


ALTER TABLE kasl.file_purge_job OWNER TO migrator;

--
-- Name: file_purge_job_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.file_purge_job ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.file_purge_job_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: file_upload_block_alert; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.file_upload_block_alert (
    id bigint NOT NULL,
    occurred_at timestamp with time zone NOT NULL,
    detected_by text NOT NULL,
    cause text,
    signature text,
    temp_name text,
    CONSTRAINT file_upload_block_alert_detected_by_ck CHECK ((((detected_by = 'scanner'::text) AND (cause IS NULL)) OR ((detected_by = 'host-antivirus'::text) AND (cause = ANY (ARRAY['removed'::text, 'unreadable'::text, 'modified'::text, 'received-unreadable'::text])) AND (signature IS NULL))))
);


ALTER TABLE kasl.file_upload_block_alert OWNER TO migrator;

--
-- Name: file_upload_block_alert_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.file_upload_block_alert ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.file_upload_block_alert_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: file_variant; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.file_variant (
    id bigint NOT NULL,
    file_id bigint NOT NULL,
    name text NOT NULL,
    storage_key text NOT NULL,
    width integer NOT NULL,
    height integer NOT NULL,
    size_bytes bigint NOT NULL
);


ALTER TABLE kasl.file_variant OWNER TO migrator;

--
-- Name: file_variant_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.file_variant ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.file_variant_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: file_vault; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.file_vault (
    id bigint NOT NULL,
    file_id bigint,
    file_public_id text NOT NULL,
    original_name text NOT NULL,
    content_type text NOT NULL,
    size_bytes bigint NOT NULL,
    sha256 text NOT NULL,
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    reason text NOT NULL,
    vault_name text NOT NULL,
    wrapped_key text,
    vaulted_at timestamp with time zone NOT NULL,
    destroyed_at timestamp with time zone,
    destroy_result text,
    CONSTRAINT file_vault_destroy_ck CHECK ((((destroyed_at IS NULL) = (destroy_result IS NULL)) AND ((destroy_result IS NULL) OR (destroy_result = ANY (ARRAY['DESTROYED'::text, 'MISSING'::text]))) AND ((destroyed_at IS NULL) = (wrapped_key IS NOT NULL)))),
    CONSTRAINT file_vault_name_ck CHECK ((vault_name ~ '^[0-9a-f]{32}\.kv$'::text)),
    CONSTRAINT file_vault_reason_ck CHECK ((reason = 'LEGAL_REQUEST'::text))
);


ALTER TABLE kasl.file_vault OWNER TO migrator;

--
-- Name: file_vault_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.file_vault ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.file_vault_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: form_reply_token; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.form_reply_token (
    id bigint NOT NULL,
    submission_id bigint NOT NULL,
    token_hash bytea NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    created_at timestamp with time zone NOT NULL
);


ALTER TABLE kasl.form_reply_token OWNER TO migrator;

--
-- Name: form_reply_token_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.form_reply_token ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.form_reply_token_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: form_submission; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.form_submission (
    id bigint NOT NULL,
    form_key text NOT NULL,
    field_values jsonb NOT NULL,
    locale text NOT NULL,
    status text NOT NULL,
    consented_at timestamp with time zone,
    consent_text text,
    policy_version text,
    handled_by bigint,
    handled_at timestamp with time zone,
    purge_at timestamp with time zone NOT NULL,
    created_at timestamp with time zone NOT NULL,
    version bigint NOT NULL,
    member_id bigint,
    reply_body text,
    replied_by bigint,
    replied_at timestamp with time zone,
    reply_updated_by bigint,
    reply_updated_at timestamp with time zone,
    list_title_hidden boolean DEFAULT false NOT NULL,
    idempotency_key uuid,
    CONSTRAINT form_submission_status_ck CHECK ((status = ANY (ARRAY['RECEIVED'::text, 'IN_PROGRESS'::text, 'ANSWERED'::text, 'CLOSED'::text])))
);


ALTER TABLE kasl.form_submission OWNER TO migrator;

--
-- Name: form_submission_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.form_submission ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.form_submission_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: host_job_missing; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.host_job_missing (
    job text NOT NULL,
    since timestamp with time zone NOT NULL
);


ALTER TABLE kasl.host_job_missing OWNER TO migrator;

--
-- Name: image_slot_state; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.image_slot_state (
    name text NOT NULL,
    definition text NOT NULL,
    previous_definition text,
    changed_at timestamp with time zone
);


ALTER TABLE kasl.image_slot_state OWNER TO migrator;

--
-- Name: internal_plan_omission; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.internal_plan_omission (
    id smallint NOT NULL,
    entity text NOT NULL,
    under_ten_thousand boolean NOT NULL,
    recorded_by bigint,
    recorded_by_name text NOT NULL,
    recorded_at timestamp with time zone NOT NULL,
    CONSTRAINT internal_plan_omission_confirmed_ck CHECK (under_ten_thousand),
    CONSTRAINT internal_plan_omission_entity_ck CHECK ((entity = ANY (ARRAY['SMALL_BUSINESS'::text, 'INDIVIDUAL'::text, 'ORGANIZATION'::text]))),
    CONSTRAINT internal_plan_omission_name_ck CHECK (((char_length(recorded_by_name) >= 1) AND (char_length(recorded_by_name) <= 200))),
    CONSTRAINT internal_plan_omission_single_ck CHECK ((id = 1))
);


ALTER TABLE kasl.internal_plan_omission OWNER TO migrator;

--
-- Name: internal_plan_read; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.internal_plan_read (
    admin_user_id bigint NOT NULL,
    version integer NOT NULL,
    read_at timestamp with time zone NOT NULL
);


ALTER TABLE kasl.internal_plan_read OWNER TO migrator;

--
-- Name: ip_access_rule; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.ip_access_rule (
    id bigint NOT NULL,
    kind text NOT NULL,
    cidr text NOT NULL,
    scope text NOT NULL,
    expires_at timestamp with time zone,
    reason text NOT NULL,
    created_by bigint,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT ip_access_rule_allow_scope_ck CHECK (((kind = 'BLOCK'::text) OR (scope = 'ADMIN'::text))),
    CONSTRAINT ip_access_rule_exception_expiry_ck CHECK (((kind <> 'ALLOW_EXCEPTION'::text) OR (expires_at IS NOT NULL))),
    CONSTRAINT ip_access_rule_kind_ck CHECK ((kind = ANY (ARRAY['ALLOW_ONLY'::text, 'ALLOW_EXCEPTION'::text, 'BLOCK'::text]))),
    CONSTRAINT ip_access_rule_scope_ck CHECK ((scope = ANY (ARRAY['ADMIN'::text, 'SITE'::text])))
);


ALTER TABLE kasl.ip_access_rule OWNER TO migrator;

--
-- Name: ip_access_rule_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.ip_access_rule ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.ip_access_rule_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: launch_step_deferral; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.launch_step_deferral (
    step text NOT NULL,
    deferred_by bigint,
    deferred_by_name text NOT NULL,
    deferred_at timestamp with time zone NOT NULL,
    CONSTRAINT launch_step_deferral_name_ck CHECK (((char_length(deferred_by_name) >= 1) AND (char_length(deferred_by_name) <= 200))),
    CONSTRAINT launch_step_deferral_step_ck CHECK ((step ~ '^[a-z][a-z0-9-]{0,63}$'::text))
);


ALTER TABLE kasl.launch_step_deferral OWNER TO migrator;

--
-- Name: legal_profile_applied; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.legal_profile_applied (
    id bigint NOT NULL,
    organization_type text NOT NULL,
    child_protection_facilities text NOT NULL,
    sensitive_membership text NOT NULL,
    telecom_business text NOT NULL,
    applied_at timestamp with time zone NOT NULL,
    damage_guarantee text NOT NULL,
    ciso text NOT NULL,
    preventive_measure_operator text NOT NULL,
    sales_kinds text NOT NULL,
    sales_buyers text NOT NULL,
    sales_recurring text NOT NULL
);


ALTER TABLE kasl.legal_profile_applied OWNER TO migrator;

--
-- Name: legal_profile_applied_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.legal_profile_applied ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.legal_profile_applied_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: legal_request; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.legal_request (
    id bigint NOT NULL,
    intake_no bigint NOT NULL,
    basis text NOT NULL,
    measure text NOT NULL,
    requester text NOT NULL,
    received_on date NOT NULL,
    due_on date,
    document_no text,
    detail text,
    work text,
    comply boolean,
    comply_reason text,
    notify_author boolean,
    notify_reason text,
    opinion text,
    status text NOT NULL,
    stage text,
    stage_on date,
    objection_from date,
    objection_restart boolean DEFAULT false NOT NULL,
    resume_restored boolean DEFAULT false NOT NULL,
    resume_check_on date,
    result_reported_on date,
    created_by bigint NOT NULL,
    created_by_name text NOT NULL,
    created_at timestamp with time zone NOT NULL,
    closed_at timestamp with time zone,
    retention_hold_reason text,
    retention_hold_review_on date,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT legal_request_basis_ck CHECK ((basis = ANY (ARRAY['ELECTION'::text, 'CANDIDATE'::text, 'KCC_ORDER'::text, 'KCSC_CORRECTION'::text, 'EXPOSED_DATA'::text, 'COPYRIGHT_ORDER'::text, 'COPYRIGHT_RECOMMENDATION'::text, 'COPYRIGHT_EMERGENCY'::text, 'COPYRIGHT_INFO_ORDER'::text, 'COPYRIGHT_TAKEDOWN'::text]))),
    CONSTRAINT legal_request_comply_ck CHECK (((comply IS NULL) = (comply_reason IS NULL))),
    CONSTRAINT legal_request_hold_ck CHECK ((((retention_hold_reason IS NULL) = (retention_hold_review_on IS NULL)) AND ((retention_hold_reason IS NULL) OR (char_length(retention_hold_reason) <= 1000)))),
    CONSTRAINT legal_request_notify_ck CHECK (((notify_author IS NULL) = (notify_reason IS NULL))),
    CONSTRAINT legal_request_requester_ck CHECK (((char_length(requester) >= 1) AND (char_length(requester) <= 100))),
    CONSTRAINT legal_request_status_ck CHECK ((status = ANY (ARRAY['OPEN'::text, 'CLOSED'::text]))),
    CONSTRAINT legal_request_text_ck CHECK ((((document_no IS NULL) OR (char_length(document_no) <= 100)) AND ((detail IS NULL) OR (char_length(detail) <= 2000)) AND ((work IS NULL) OR (char_length(work) <= 500)) AND ((comply_reason IS NULL) OR (char_length(comply_reason) <= 1000)) AND ((notify_reason IS NULL) OR (char_length(notify_reason) <= 1000))))
);


ALTER TABLE kasl.legal_request OWNER TO migrator;

--
-- Name: legal_request_contact; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.legal_request_contact (
    request_id bigint NOT NULL,
    kind text NOT NULL,
    sealed text NOT NULL,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT legal_request_contact_kind_ck CHECK ((kind = ANY (ARRAY['CLAIMANT'::text, 'RESUME_REQUESTER'::text, 'CANDIDATE'::text])))
);


ALTER TABLE kasl.legal_request_contact OWNER TO migrator;

--
-- Name: legal_request_event; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.legal_request_event (
    id bigint NOT NULL,
    request_id bigint NOT NULL,
    kind text NOT NULL,
    occurred_on date NOT NULL,
    channel text,
    result text,
    note text,
    created_by bigint,
    created_by_name text,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT legal_request_event_note_ck CHECK ((((note IS NULL) OR (char_length(note) <= 1000)) AND ((channel IS NULL) OR (char_length(channel) <= 50)) AND ((result IS NULL) OR (char_length(result) <= 200))))
);


ALTER TABLE kasl.legal_request_event OWNER TO migrator;

--
-- Name: legal_request_event_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.legal_request_event ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.legal_request_event_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: legal_request_file; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.legal_request_file (
    id bigint NOT NULL,
    request_id bigint NOT NULL,
    vault_id bigint NOT NULL,
    kind text NOT NULL,
    created_by bigint NOT NULL,
    created_by_name text NOT NULL,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT legal_request_file_kind_ck CHECK ((kind = ANY (ARRAY['REQUEST'::text, 'RESUME_REQUEST'::text, 'ATTACHMENT'::text])))
);


ALTER TABLE kasl.legal_request_file OWNER TO migrator;

--
-- Name: legal_request_file_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.legal_request_file ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.legal_request_file_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: legal_request_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.legal_request ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.legal_request_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: legal_request_intake_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

CREATE SEQUENCE kasl.legal_request_intake_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


ALTER SEQUENCE kasl.legal_request_intake_seq OWNER TO migrator;

--
-- Name: legal_request_target; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.legal_request_target (
    id bigint NOT NULL,
    request_id bigint NOT NULL,
    target_type text NOT NULL,
    target_id bigint NOT NULL,
    report_id bigint,
    location text,
    author_member_id bigint
);


ALTER TABLE kasl.legal_request_target OWNER TO migrator;

--
-- Name: legal_request_target_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.legal_request_target ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.legal_request_target_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: mail_batch; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.mail_batch (
    id bigint NOT NULL,
    total integer NOT NULL,
    sent integer DEFAULT 0 NOT NULL,
    failed integer DEFAULT 0 NOT NULL,
    opened_at timestamp with time zone NOT NULL,
    service_failures integer DEFAULT 0 NOT NULL,
    paused_until timestamp with time zone,
    CONSTRAINT mail_batch_counts_ck CHECK (((sent >= 0) AND (failed >= 0) AND ((sent + failed) <= total))),
    CONSTRAINT mail_batch_service_failures_ck CHECK ((service_failures >= 0))
);


ALTER TABLE kasl.mail_batch OWNER TO migrator;

--
-- Name: mail_batch_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.mail_batch ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.mail_batch_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: mail_health; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.mail_health (
    id smallint NOT NULL,
    consecutive_failures integer DEFAULT 0 NOT NULL,
    last_success_at timestamp with time zone,
    last_failure_at timestamp with time zone,
    CONSTRAINT mail_health_failures_ck CHECK ((consecutive_failures >= 0)),
    CONSTRAINT mail_health_single_row_ck CHECK ((id = 1))
);


ALTER TABLE kasl.mail_health OWNER TO migrator;

--
-- Name: mail_outbox; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.mail_outbox (
    id bigint NOT NULL,
    kind text NOT NULL,
    recipient text,
    locale text NOT NULL,
    subject text,
    body text,
    body_html text,
    status text NOT NULL,
    attempts integer DEFAULT 0 NOT NULL,
    next_attempt_at timestamp with time zone,
    last_error text,
    created_at timestamp with time zone NOT NULL,
    sent_at timestamp with time zone,
    recipient_key text,
    attachment_vault_ids bigint[],
    batch_id bigint,
    CONSTRAINT mail_outbox_attempts_ck CHECK ((attempts >= 0)),
    CONSTRAINT mail_outbox_status_ck CHECK ((status = ANY (ARRAY['PENDING'::text, 'SENT'::text, 'FAILED'::text])))
);


ALTER TABLE kasl.mail_outbox OWNER TO migrator;

--
-- Name: mail_outbox_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.mail_outbox ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.mail_outbox_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: maintenance_preview_link; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.maintenance_preview_link (
    id bigint NOT NULL,
    round text NOT NULL,
    token_hash bytea NOT NULL,
    label text,
    expires_at timestamp with time zone NOT NULL,
    created_at timestamp with time zone NOT NULL,
    first_used_at timestamp with time zone,
    CONSTRAINT maintenance_preview_link_label_ck CHECK (((label IS NULL) OR (length(label) <= 40)))
);


ALTER TABLE kasl.maintenance_preview_link OWNER TO migrator;

--
-- Name: maintenance_preview_link_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.maintenance_preview_link ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.maintenance_preview_link_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: maintenance_preview_round; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.maintenance_preview_round (
    round text NOT NULL,
    signing_key bytea NOT NULL,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT maintenance_preview_round_key_ck CHECK ((octet_length(signing_key) = 32)),
    CONSTRAINT maintenance_preview_round_round_ck CHECK ((length(round) <= 200))
);


ALTER TABLE kasl.maintenance_preview_round OWNER TO migrator;

--
-- Name: maintenance_schedule; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.maintenance_schedule (
    id bigint NOT NULL,
    starts_at timestamp with time zone NOT NULL,
    ends_at timestamp with time zone NOT NULL,
    reasons jsonb DEFAULT '{}'::jsonb NOT NULL,
    updated_by bigint,
    updated_by_name text NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT maintenance_schedule_period_ck CHECK ((starts_at < ends_at)),
    CONSTRAINT maintenance_schedule_reasons_ck CHECK ((jsonb_typeof(reasons) = 'object'::text))
);


ALTER TABLE kasl.maintenance_schedule OWNER TO migrator;

--
-- Name: maintenance_schedule_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.maintenance_schedule ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.maintenance_schedule_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member (
    id bigint NOT NULL,
    email text NOT NULL,
    nickname text NOT NULL,
    nickname_key text NOT NULL,
    locale text NOT NULL,
    status text NOT NULL,
    password_hash text,
    failed_login_count integer DEFAULT 0 NOT NULL,
    locked_until timestamp with time zone,
    two_step_locked_until timestamp with time zone,
    last_login_at timestamp with time zone,
    email_verified_at timestamp with time zone NOT NULL,
    status_changed_at timestamp with time zone NOT NULL,
    suspended_at timestamp with time zone,
    identity_check boolean DEFAULT false NOT NULL,
    two_step_enabled_at timestamp with time zone,
    policy_version text,
    terms_version integer NOT NULL,
    terms_agreed_at timestamp with time zone NOT NULL,
    dormant_notice_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT member_email_ck CHECK (((email = lower(email)) AND (char_length(email) <= 254))),
    CONSTRAINT member_identity_check_ck CHECK (((NOT identity_check) OR (status = 'SUSPENDED'::text))),
    CONSTRAINT member_status_ck CHECK ((status = ANY (ARRAY['APPROVAL_PENDING'::text, 'ACTIVE'::text, 'SUSPENDED'::text, 'GUARDIAN_REQUIRED'::text]))),
    CONSTRAINT member_suspended_at_ck CHECK (((status = 'SUSPENDED'::text) = (suspended_at IS NOT NULL))),
    CONSTRAINT member_terms_version_ck CHECK ((terms_version >= 1))
);


ALTER TABLE kasl.member OWNER TO migrator;

--
-- Name: member_consent; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_consent (
    id bigint NOT NULL,
    member_id bigint NOT NULL,
    item text NOT NULL,
    version text NOT NULL,
    agreed_at timestamp with time zone NOT NULL,
    withdrawn_at timestamp with time zone,
    guardian_provider text,
    guardian_di_hmac text,
    guardian_statement_version text
);


ALTER TABLE kasl.member_consent OWNER TO migrator;

--
-- Name: member_consent_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.member_consent ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.member_consent_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member_credential; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_credential (
    id bigint NOT NULL,
    member_id bigint NOT NULL,
    credential_id bytea NOT NULL,
    public_key bytea NOT NULL,
    aaguid bytea NOT NULL,
    sign_count bigint NOT NULL,
    uv_initialized boolean NOT NULL,
    backup_eligible boolean NOT NULL,
    backup_state boolean NOT NULL,
    name text NOT NULL,
    created_at timestamp with time zone NOT NULL,
    last_used_at timestamp with time zone,
    CONSTRAINT member_credential_name_ck CHECK (((char_length(name) >= 1) AND (char_length(name) <= 50)))
);


ALTER TABLE kasl.member_credential OWNER TO migrator;

--
-- Name: member_credential_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.member_credential ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.member_credential_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member_email_code; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_email_code (
    id bigint NOT NULL,
    purpose text NOT NULL,
    binding_hash text NOT NULL,
    member_id bigint,
    email text NOT NULL,
    locale text NOT NULL,
    code_hash text NOT NULL,
    attempts integer DEFAULT 0 NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    verified_at timestamp with time zone,
    verified_until timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    extensions integer DEFAULT 0 NOT NULL,
    verified_extensions integer DEFAULT 0 NOT NULL,
    CONSTRAINT member_email_code_email_ck CHECK (((email = lower(email)) AND (char_length(email) <= 254))),
    CONSTRAINT member_email_code_extensions_ck CHECK (((extensions >= 0) AND (extensions <= 10))),
    CONSTRAINT member_email_code_member_ck CHECK (((purpose = 'SIGNUP'::text) = (member_id IS NULL))),
    CONSTRAINT member_email_code_purpose_ck CHECK ((purpose = ANY (ARRAY['SIGNUP'::text, 'EMAIL_CHANGE'::text, 'LOGIN'::text, 'TWO_STEP_ENABLE'::text, 'TWO_STEP_DISABLE'::text, 'PASSKEY_REGISTER'::text, 'EMAIL_CHANGE_CONFIRM'::text, 'WITHDRAW'::text]))),
    CONSTRAINT member_email_code_verified_extensions_ck CHECK (((verified_extensions >= 0) AND (verified_extensions <= 10)))
);


ALTER TABLE kasl.member_email_code OWNER TO migrator;

--
-- Name: member_email_code_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.member_email_code ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.member_email_code_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member_guardian; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_guardian (
    member_id bigint NOT NULL,
    expires_at timestamp with time zone,
    requested_at timestamp with time zone NOT NULL,
    consented_at timestamp with time zone,
    provider text,
    di_hmac text,
    statement_version text,
    basis text,
    turned_14_at timestamp with time zone,
    notice_due boolean DEFAULT false NOT NULL,
    CONSTRAINT member_guardian_provider_ck CHECK (((provider IS NULL) OR (provider ~ '^[a-z][a-z0-9-]{0,29}$'::text))),
    CONSTRAINT member_guardian_state_ck CHECK ((((consented_at IS NULL) AND (expires_at IS NOT NULL) AND (provider IS NULL) AND (di_hmac IS NULL) AND (statement_version IS NULL) AND (basis IS NULL) AND (turned_14_at IS NULL)) OR ((consented_at IS NOT NULL) AND (expires_at IS NULL) AND (provider IS NOT NULL) AND (di_hmac IS NOT NULL) AND (statement_version IS NOT NULL) AND (basis = ANY (ARRAY['signup'::text, 'restore'::text])) AND (NOT notice_due))))
);


ALTER TABLE kasl.member_guardian OWNER TO migrator;

--
-- Name: member_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.member ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.member_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member_identity; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_identity (
    member_id bigint NOT NULL,
    provider text NOT NULL,
    di_hmac text,
    adult_verified_on date,
    name text,
    ci_encrypted bytea,
    verified_at timestamp with time zone NOT NULL,
    CONSTRAINT member_identity_name_ck CHECK (((name IS NULL) OR (char_length(name) <= 100)))
);


ALTER TABLE kasl.member_identity OWNER TO migrator;

--
-- Name: member_incident_recipient; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_incident_recipient (
    id bigint NOT NULL,
    notice_id bigint NOT NULL,
    member_id bigint NOT NULL
);


ALTER TABLE kasl.member_incident_recipient OWNER TO migrator;

--
-- Name: member_incident_recipient_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.member_incident_recipient ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.member_incident_recipient_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member_invite; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_invite (
    id bigint NOT NULL,
    email text NOT NULL,
    locale text NOT NULL,
    token_hash text NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    invited_by bigint,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT member_invite_email_ck CHECK (((email = lower(email)) AND (char_length(email) <= 254)))
);


ALTER TABLE kasl.member_invite OWNER TO migrator;

--
-- Name: member_invite_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.member_invite ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.member_invite_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member_job_state; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_job_state (
    id bigint NOT NULL,
    job text NOT NULL,
    failed_at timestamp with time zone,
    failure_count integer DEFAULT 0 NOT NULL
);


ALTER TABLE kasl.member_job_state OWNER TO migrator;

--
-- Name: member_job_state_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.member_job_state ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.member_job_state_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member_keep_login; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_keep_login (
    id bigint NOT NULL,
    member_id bigint NOT NULL,
    series_hash text NOT NULL,
    token_hash text NOT NULL,
    previous_token_hash text,
    rotated_at timestamp with time zone,
    session_id bigint,
    device_label text,
    created_at timestamp with time zone NOT NULL,
    last_used_at timestamp with time zone NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    CONSTRAINT member_keep_login_label_ck CHECK ((char_length(device_label) <= 60))
);


ALTER TABLE kasl.member_keep_login OWNER TO migrator;

--
-- Name: member_keep_login_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.member_keep_login ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.member_keep_login_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member_login_ip; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_login_ip (
    id bigint NOT NULL,
    member_id bigint NOT NULL,
    ip_hash text NOT NULL,
    first_seen_at timestamp with time zone NOT NULL,
    last_seen_at timestamp with time zone NOT NULL
);


ALTER TABLE kasl.member_login_ip OWNER TO migrator;

--
-- Name: member_login_ip_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.member_login_ip ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.member_login_ip_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member_passkey_handle; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_passkey_handle (
    member_id bigint NOT NULL,
    user_handle bytea NOT NULL,
    created_at timestamp with time zone NOT NULL
);


ALTER TABLE kasl.member_passkey_handle OWNER TO migrator;

--
-- Name: member_reset_notice; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_reset_notice (
    member_id bigint NOT NULL,
    created_at timestamp with time zone NOT NULL
);


ALTER TABLE kasl.member_reset_notice OWNER TO migrator;

--
-- Name: member_scheduled_suspension; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_scheduled_suspension (
    id bigint NOT NULL,
    member_id bigint NOT NULL,
    starts_at timestamp with time zone NOT NULL,
    ends_at timestamp with time zone NOT NULL,
    source text NOT NULL,
    request_id bigint NOT NULL,
    first_request_id bigint NOT NULL,
    created_at timestamp with time zone NOT NULL,
    started_at timestamp with time zone,
    ended_at timestamp with time zone,
    CONSTRAINT member_scheduled_suspension_period_ck CHECK ((ends_at > starts_at)),
    CONSTRAINT member_scheduled_suspension_source_ck CHECK (((char_length(source) >= 1) AND (char_length(source) <= 50)))
);


ALTER TABLE kasl.member_scheduled_suspension OWNER TO migrator;

--
-- Name: member_scheduled_suspension_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.member_scheduled_suspension ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.member_scheduled_suspension_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member_session; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_session (
    id bigint NOT NULL,
    member_id bigint NOT NULL,
    token_hash text NOT NULL,
    created_at timestamp with time zone NOT NULL,
    last_activity_at timestamp with time zone NOT NULL,
    self_check_attempts integer DEFAULT 0 NOT NULL
);


ALTER TABLE kasl.member_session OWNER TO migrator;

--
-- Name: member_session_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.member_session ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.member_session_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member_social; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_social (
    id bigint NOT NULL,
    member_id bigint NOT NULL,
    provider text NOT NULL,
    provider_user_id text NOT NULL,
    linked_at timestamp with time zone NOT NULL,
    CONSTRAINT member_social_provider_ck CHECK ((provider ~ '^[a-z][a-z0-9-]{0,29}$'::text))
);


ALTER TABLE kasl.member_social OWNER TO migrator;

--
-- Name: member_social_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.member_social ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.member_social_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member_terms_history; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_terms_history (
    member_id bigint NOT NULL,
    version integer NOT NULL,
    agreed_at timestamp with time zone NOT NULL,
    CONSTRAINT member_terms_history_version_ck CHECK ((version >= 1))
);


ALTER TABLE kasl.member_terms_history OWNER TO migrator;

--
-- Name: member_token; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_token (
    id bigint NOT NULL,
    member_id bigint NOT NULL,
    kind text NOT NULL,
    token_hash text NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    used_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT member_token_kind_ck CHECK ((kind = 'RESET'::text))
);


ALTER TABLE kasl.member_token OWNER TO migrator;

--
-- Name: member_token_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.member_token ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.member_token_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member_upload; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_upload (
    id bigint NOT NULL,
    member_id bigint NOT NULL,
    file_public_id text NOT NULL,
    size_bytes bigint NOT NULL,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT member_upload_size_ck CHECK ((size_bytes >= 0))
);


ALTER TABLE kasl.member_upload OWNER TO migrator;

--
-- Name: member_upload_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.member_upload ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.member_upload_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member_usage_notice_refusal; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.member_usage_notice_refusal (
    member_id bigint NOT NULL,
    refused_at timestamp with time zone NOT NULL,
    method text NOT NULL,
    received_on date,
    CONSTRAINT member_usage_notice_refusal_check CHECK (((method = ANY (ARRAY['SELF'::text, 'MAIL_LINK'::text])) = (received_on IS NULL))),
    CONSTRAINT member_usage_notice_refusal_method_check CHECK ((method = ANY (ARRAY['SELF'::text, 'MAIL_LINK'::text, 'PHONE'::text, 'PAPER'::text, 'EMAIL_REPLY'::text, 'VISIT'::text, 'OTHER'::text])))
);


ALTER TABLE kasl.member_usage_notice_refusal OWNER TO migrator;

--
-- Name: policy_document; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.policy_document (
    id bigint NOT NULL,
    kind text NOT NULL,
    version integer NOT NULL,
    status text NOT NULL,
    effective_from timestamp with time zone,
    effective_to timestamp with time zone,
    body_html text NOT NULL,
    html_sanitizer_version integer NOT NULL,
    generated_from jsonb NOT NULL,
    major_change boolean NOT NULL,
    reconsent_required boolean NOT NULL,
    change_reason text,
    approved_by_name text,
    approved_by_title text,
    approved_at date,
    approval_ref text,
    created_by bigint,
    created_at timestamp with time zone NOT NULL,
    updated_by bigint,
    updated_at timestamp with time zone NOT NULL,
    lock_version bigint NOT NULL,
    privacy_checked_version integer,
    CONSTRAINT policy_document_effective_ck CHECK (((status = 'DRAFT'::text) OR (effective_from IS NOT NULL))),
    CONSTRAINT policy_document_kind_ck CHECK ((kind = ANY (ARRAY['PRIVACY_POLICY'::text, 'INTERNAL_PLAN'::text, 'CHILD_PRIVACY'::text, 'TERMS'::text]))),
    CONSTRAINT policy_document_status_ck CHECK ((status = ANY (ARRAY['DRAFT'::text, 'SCHEDULED'::text, 'CURRENT'::text, 'ARCHIVED'::text]))),
    CONSTRAINT policy_document_version_ck CHECK ((version >= 1))
);


ALTER TABLE kasl.policy_document OWNER TO migrator;

--
-- Name: policy_document_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.policy_document ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.policy_document_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: popup_zone_item; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.popup_zone_item (
    id bigint NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    deleted_at timestamp with time zone,
    deleted_by bigint,
    title text NOT NULL,
    body_text text,
    link_url text,
    new_window boolean DEFAULT false NOT NULL,
    placement text NOT NULL,
    locale text NOT NULL,
    starts_at timestamp with time zone NOT NULL,
    ends_at timestamp with time zone,
    sort_order integer NOT NULL,
    CONSTRAINT popup_zone_item_period_ck CHECK (((ends_at IS NULL) OR (ends_at > starts_at))),
    CONSTRAINT popup_zone_item_placement_ck CHECK ((placement = ANY (ARRAY['TOP'::text, 'LEFT'::text, 'RIGHT'::text, 'CONTENT'::text])))
);


ALTER TABLE kasl.popup_zone_item OWNER TO migrator;

--
-- Name: popup_zone_item_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.popup_zone_item ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.popup_zone_item_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: privacy_incident; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.privacy_incident (
    id bigint NOT NULL,
    title text NOT NULL,
    kind text NOT NULL,
    known_at timestamp with time zone NOT NULL,
    breach_confirmed_at timestamp with time zone,
    known_how text NOT NULL,
    occurred_note text,
    affected_groups text[] NOT NULL,
    subject_estimate integer,
    sensitive_or_unique text NOT NULL,
    external_intrusion text NOT NULL,
    report_status text NOT NULL,
    reported_at timestamp with time zone,
    report_note text,
    intrusion_report_status text,
    intrusion_reported_at timestamp with time zone,
    intrusion_report_note text,
    mitigation text,
    late_reason text,
    status text NOT NULL,
    closed_at timestamp with time zone,
    created_by bigint,
    created_by_name text NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_by_name text,
    updated_at timestamp with time zone,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT privacy_incident_confirmed_ck CHECK (((breach_confirmed_at IS NULL) OR ((kind = 'BREACH'::text) AND (breach_confirmed_at >= known_at)))),
    CONSTRAINT privacy_incident_estimate_ck CHECK ((subject_estimate >= 0)),
    CONSTRAINT privacy_incident_groups_ck CHECK ((((cardinality(affected_groups) >= 1) AND (cardinality(affected_groups) <= 6)) AND (affected_groups <@ ARRAY['MEMBERS'::text, 'FORM_SUBMITTERS'::text, 'GUEST_COMMENTERS'::text, 'REPORTERS'::text, 'ADMINS'::text, 'OTHER'::text]))),
    CONSTRAINT privacy_incident_intrusion_ck CHECK ((external_intrusion = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text]))),
    CONSTRAINT privacy_incident_intrusion_note_ck CHECK (((char_length(intrusion_report_note) >= 1) AND (char_length(intrusion_report_note) <= 500))),
    CONSTRAINT privacy_incident_intrusion_report_ck CHECK (((intrusion_report_status = ANY (ARRAY['REPORTED'::text, 'PENDING'::text, 'COVERED'::text, 'NOT_APPLICABLE'::text])) AND ((intrusion_report_status = 'REPORTED'::text) = (intrusion_reported_at IS NOT NULL)) AND ((intrusion_report_status <> ALL (ARRAY['COVERED'::text, 'NOT_APPLICABLE'::text])) OR (intrusion_report_note IS NOT NULL)))),
    CONSTRAINT privacy_incident_kind_ck CHECK ((kind = ANY (ARRAY['BREACH'::text, 'POSSIBILITY'::text]))),
    CONSTRAINT privacy_incident_known_how_ck CHECK (((char_length(known_how) >= 1) AND (char_length(known_how) <= 500))),
    CONSTRAINT privacy_incident_late_ck CHECK (((char_length(late_reason) >= 1) AND (char_length(late_reason) <= 500))),
    CONSTRAINT privacy_incident_mitigation_ck CHECK (((char_length(mitigation) >= 1) AND (char_length(mitigation) <= 1000))),
    CONSTRAINT privacy_incident_occurred_ck CHECK (((char_length(occurred_note) >= 1) AND (char_length(occurred_note) <= 500))),
    CONSTRAINT privacy_incident_report_ck CHECK (((report_status = ANY (ARRAY['REPORTED'::text, 'PENDING'::text, 'NOT_REQUIRED'::text, 'MITIGATED'::text])) AND ((report_status = 'REPORTED'::text) = (reported_at IS NOT NULL)) AND ((report_status <> ALL (ARRAY['NOT_REQUIRED'::text, 'MITIGATED'::text])) OR (report_note IS NOT NULL)))),
    CONSTRAINT privacy_incident_report_note_ck CHECK (((char_length(report_note) >= 1) AND (char_length(report_note) <= 500))),
    CONSTRAINT privacy_incident_sensitive_ck CHECK ((sensitive_or_unique = ANY (ARRAY['YES'::text, 'NO'::text, 'UNKNOWN'::text]))),
    CONSTRAINT privacy_incident_status_ck CHECK (((status = ANY (ARRAY['OPEN'::text, 'CLOSED'::text])) AND ((status = 'CLOSED'::text) = (closed_at IS NOT NULL)) AND ((status = 'OPEN'::text) OR (mitigation IS NOT NULL)))),
    CONSTRAINT privacy_incident_title_ck CHECK (((char_length(title) >= 1) AND (char_length(title) <= 200)))
);


ALTER TABLE kasl.privacy_incident OWNER TO migrator;

--
-- Name: privacy_incident_form_recipient; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.privacy_incident_form_recipient (
    id bigint NOT NULL,
    notice_id bigint NOT NULL,
    submission_id bigint NOT NULL,
    email_field text NOT NULL
);


ALTER TABLE kasl.privacy_incident_form_recipient OWNER TO migrator;

--
-- Name: privacy_incident_form_recipient_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.privacy_incident_form_recipient ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.privacy_incident_form_recipient_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: privacy_incident_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.privacy_incident ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.privacy_incident_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: privacy_incident_notice; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.privacy_incident_notice (
    id bigint NOT NULL,
    incident_id bigint NOT NULL,
    kind text NOT NULL,
    channel text NOT NULL,
    audience text,
    recipient_count integer,
    unknown_contact_count integer,
    first_noticed_count integer,
    first_breach_noticed_count integer,
    breach_wording boolean NOT NULL,
    variant text NOT NULL,
    contents jsonb NOT NULL,
    content_hash text NOT NULL,
    answers jsonb,
    purpose text,
    manual_method text,
    posting_location text,
    posting_from date,
    posting_until date,
    mail_batch_id bigint,
    failed_mails_confirmed integer DEFAULT 0 NOT NULL,
    sent_at timestamp with time zone NOT NULL,
    created_by bigint,
    created_by_name text NOT NULL,
    CONSTRAINT privacy_incident_notice_audience_ck CHECK (((char_length(audience) >= 1) AND (char_length(audience) <= 200))),
    CONSTRAINT privacy_incident_notice_channel_ck CHECK (((channel ~ '^[a-z][a-z-]*$'::text) OR (channel = ANY (ARRAY['MANUAL'::text, 'POSTING'::text])))),
    CONSTRAINT privacy_incident_notice_count_ck CHECK (((recipient_count >= 0) AND (unknown_contact_count >= 0))),
    CONSTRAINT privacy_incident_notice_failed_ck CHECK ((failed_mails_confirmed >= 0)),
    CONSTRAINT privacy_incident_notice_hash_ck CHECK ((content_hash ~ '^[0-9a-f]{64}$'::text)),
    CONSTRAINT privacy_incident_notice_kind_ck CHECK ((kind = ANY (ARRAY['BREACH'::text, 'POSSIBILITY'::text, 'FOLLOW_UP'::text, 'NOT_LEAKED'::text]))),
    CONSTRAINT privacy_incident_notice_manual_ck CHECK ((((channel = 'MANUAL'::text) = (manual_method IS NOT NULL)) AND ((manual_method IS NULL) OR ((char_length(manual_method) >= 1) AND (char_length(manual_method) <= 500))))),
    CONSTRAINT privacy_incident_notice_people_ck CHECK ((((first_noticed_count >= 0) AND (first_noticed_count <= recipient_count)) AND ((first_breach_noticed_count >= 0) AND (first_breach_noticed_count <= recipient_count)) AND (breach_wording OR (COALESCE(first_breach_noticed_count, 0) = 0)) AND ((channel = ANY (ARRAY['MANUAL'::text, 'POSTING'::text])) = (first_noticed_count IS NULL)) AND ((first_noticed_count IS NULL) = (first_breach_noticed_count IS NULL)))),
    CONSTRAINT privacy_incident_notice_posting_ck CHECK ((((channel = 'POSTING'::text) = (posting_location IS NOT NULL)) AND ((posting_location IS NULL) OR (((char_length(posting_location) >= 1) AND (char_length(posting_location) <= 500)) AND (posting_from IS NOT NULL) AND (posting_until IS NOT NULL) AND (posting_until >= (posting_from + 30)))))),
    CONSTRAINT privacy_incident_notice_purpose_ck CHECK (((purpose IS NULL) OR ((kind = 'FOLLOW_UP'::text) AND (purpose = ANY (ARRAY['UPDATE'::text, 'CORRECTION'::text]))))),
    CONSTRAINT privacy_incident_notice_variant_ck CHECK ((variant = ANY (ARRAY['ALL'::text, 'MEMBERS'::text, 'FORM_SUBMITTERS'::text, 'GUEST_COMMENTERS'::text, 'REPORTERS'::text, 'ADMINS'::text, 'OTHER'::text, 'POSTING'::text, 'OTHER_TEXT'::text]))),
    CONSTRAINT privacy_incident_notice_wording_ck CHECK (((kind = 'FOLLOW_UP'::text) OR (breach_wording = (kind = 'BREACH'::text))))
);


ALTER TABLE kasl.privacy_incident_notice OWNER TO migrator;

--
-- Name: privacy_incident_notice_draft; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.privacy_incident_notice_draft (
    incident_id bigint NOT NULL,
    kind text NOT NULL,
    purpose text,
    incident_kind text NOT NULL,
    answers jsonb NOT NULL,
    texts jsonb NOT NULL,
    languages jsonb NOT NULL,
    posting_built_from text,
    basis_notice_id bigint,
    version bigint DEFAULT 0 NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    updated_by bigint,
    updated_by_name text NOT NULL,
    CONSTRAINT privacy_incident_notice_draft_incident_kind_ck CHECK ((incident_kind = ANY (ARRAY['BREACH'::text, 'POSSIBILITY'::text]))),
    CONSTRAINT privacy_incident_notice_draft_kind_ck CHECK ((kind = ANY (ARRAY['BREACH'::text, 'POSSIBILITY'::text, 'FOLLOW_UP'::text, 'NOT_LEAKED'::text]))),
    CONSTRAINT privacy_incident_notice_draft_purpose_ck CHECK ((((kind = 'FOLLOW_UP'::text) = (purpose IS NOT NULL)) AND ((purpose IS NULL) OR (purpose = ANY (ARRAY['UPDATE'::text, 'CORRECTION'::text])))))
);


ALTER TABLE kasl.privacy_incident_notice_draft OWNER TO migrator;

--
-- Name: privacy_incident_notice_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.privacy_incident_notice ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.privacy_incident_notice_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: privacy_provision; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.privacy_provision (
    id bigint NOT NULL,
    hold_id bigint,
    requested_on date,
    requester text,
    use_type text NOT NULL,
    status text NOT NULL,
    request_type text,
    recipient_org text NOT NULL,
    recipient_contact text,
    purpose text NOT NULL,
    legal_basis_note text,
    items text NOT NULL,
    provided_on date,
    period_note text,
    form text,
    limitation_request text,
    access_visibility text,
    hidden_basis text,
    choice_reason text,
    closed_at timestamp with time zone,
    created_by bigint,
    created_by_name text NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_by_name text,
    updated_at timestamp with time zone,
    version bigint DEFAULT 0 NOT NULL,
    series_of bigint,
    basis_article text,
    basis_item integer,
    basis_judgement jsonb,
    recipient_revision integer,
    recipient_id bigint,
    CONSTRAINT privacy_provision_article17_ck CHECK (((basis_article <> ALL (ARRAY['A17_1_1'::text, 'A17_1_2'::text, 'A17_4'::text])) OR ((recipient_revision IS NOT NULL) AND (use_type = 'THIRD_PARTY'::text) AND (status = 'PROVIDED'::text)))),
    CONSTRAINT privacy_provision_basis_ck CHECK ((((status = 'PROVIDED'::text) = (basis_article IS NOT NULL)) AND ((basis_article IS NOT NULL) OR ((basis_item IS NULL) AND (legal_basis_note IS NULL))) AND ((basis_article IS NULL) OR ((basis_article = ANY (ARRAY['WARRANT'::text, 'A17_1_1'::text, 'A17_4'::text])) AND (basis_item IS NULL)) OR ((basis_article = 'A17_1_2'::text) AND (basis_item IS NOT NULL) AND (basis_item = ANY (ARRAY[2, 3, 5, 6, 7]))) OR ((basis_article = 'A18_2'::text) AND (basis_item IS NOT NULL) AND (basis_item = ANY (ARRAY[1, 2, 3, 5, 6, 7, 8, 9, 10])))))),
    CONSTRAINT privacy_provision_basis_note_ck CHECK (((char_length(legal_basis_note) >= 1) AND (char_length(legal_basis_note) <= 500))),
    CONSTRAINT privacy_provision_choice_reason_ck CHECK (((char_length(choice_reason) >= 1) AND (char_length(choice_reason) <= 500))),
    CONSTRAINT privacy_provision_form_ck CHECK (((char_length(form) >= 1) AND (char_length(form) <= 200))),
    CONSTRAINT privacy_provision_items_ck CHECK (((char_length(items) >= 1) AND (char_length(items) <= 500))),
    CONSTRAINT privacy_provision_limitation_ck CHECK ((((limitation_request IS NULL) OR ((char_length(limitation_request) >= 1) AND (char_length(limitation_request) <= 500))) AND ((status <> 'PROVIDED'::text) OR (basis_article <> 'A18_2'::text) OR (use_type <> 'THIRD_PARTY'::text) OR (limitation_request IS NOT NULL)))),
    CONSTRAINT privacy_provision_period_ck CHECK (((char_length(period_note) >= 1) AND (char_length(period_note) <= 200))),
    CONSTRAINT privacy_provision_provided_ck CHECK (((status = 'PROVIDED'::text) = (provided_on IS NOT NULL))),
    CONSTRAINT privacy_provision_purpose_ck CHECK (((char_length(purpose) >= 1) AND (char_length(purpose) <= 500))),
    CONSTRAINT privacy_provision_recipient_ck CHECK (((char_length(recipient_org) >= 1) AND (char_length(recipient_org) <= 200))),
    CONSTRAINT privacy_provision_recipient_contact_ck CHECK (((char_length(recipient_contact) >= 1) AND (char_length(recipient_contact) <= 200))),
    CONSTRAINT privacy_provision_request_type_ck CHECK ((request_type = ANY (ARRAY['WARRANT'::text, 'VOLUNTARY'::text]))),
    CONSTRAINT privacy_provision_requester_ck CHECK (((char_length(requester) >= 1) AND (char_length(requester) <= 200))),
    CONSTRAINT privacy_provision_status_ck CHECK ((status = ANY (ARRAY['PROVIDED'::text, 'WARRANT_REQUESTED'::text, 'REFUSED'::text]))),
    CONSTRAINT privacy_provision_use_type_ck CHECK ((use_type = ANY (ARRAY['PURPOSE_OUT_USE'::text, 'THIRD_PARTY'::text]))),
    CONSTRAINT privacy_provision_visibility_ck CHECK ((((access_visibility = ANY (ARRAY['SHOWN'::text, 'HIDDEN'::text])) = (status = 'PROVIDED'::text)) AND ((access_visibility IS NULL) OR (access_visibility = ANY (ARRAY['SHOWN'::text, 'HIDDEN'::text]))) AND ((access_visibility = 'HIDDEN'::text) = (hidden_basis IS NOT NULL)) AND ((hidden_basis IS NULL) OR ((char_length(hidden_basis) >= 1) AND (char_length(hidden_basis) <= 500))))),
    CONSTRAINT privacy_provision_warrant_requested_ck CHECK (((status <> 'WARRANT_REQUESTED'::text) OR ((request_type IS NOT NULL) AND (request_type = 'VOLUNTARY'::text))))
);


ALTER TABLE kasl.privacy_provision OWNER TO migrator;

--
-- Name: privacy_provision_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.privacy_provision ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.privacy_provision_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: privacy_provision_scope; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.privacy_provision_scope (
    id bigint NOT NULL,
    provision_id bigint NOT NULL,
    "position" integer NOT NULL,
    method text NOT NULL,
    subject_type text,
    condition jsonb,
    condition_summary text,
    as_of date,
    description text,
    source_location text,
    count_at_record integer,
    CONSTRAINT privacy_provision_scope_count_ck CHECK ((((method = 'UNLISTED'::text) OR (count_at_record IS NOT NULL)) AND ((count_at_record IS NULL) OR (count_at_record >= 0)))),
    CONSTRAINT privacy_provision_scope_description_ck CHECK (((char_length(description) >= 1) AND (char_length(description) <= 500))),
    CONSTRAINT privacy_provision_scope_group_ck CHECK (((method = 'GROUP'::text) = ((condition IS NOT NULL) AND (condition_summary IS NOT NULL) AND (as_of IS NOT NULL)))),
    CONSTRAINT privacy_provision_scope_method_ck CHECK ((method = ANY (ARRAY['PICKED'::text, 'GROUP'::text, 'UNLISTED'::text]))),
    CONSTRAINT privacy_provision_scope_source_ck CHECK (((char_length(source_location) >= 1) AND (char_length(source_location) <= 500))),
    CONSTRAINT privacy_provision_scope_summary_ck CHECK (((char_length(condition_summary) >= 1) AND (char_length(condition_summary) <= 1000))),
    CONSTRAINT privacy_provision_scope_type_ck CHECK (((method = 'UNLISTED'::text) = (subject_type IS NULL))),
    CONSTRAINT privacy_provision_scope_unlisted_ck CHECK (((method = 'UNLISTED'::text) = ((description IS NOT NULL) AND (source_location IS NOT NULL))))
);


ALTER TABLE kasl.privacy_provision_scope OWNER TO migrator;

--
-- Name: privacy_provision_scope_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.privacy_provision_scope ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.privacy_provision_scope_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: privacy_provision_subject; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.privacy_provision_subject (
    scope_id bigint NOT NULL,
    subject_type text NOT NULL,
    subject_id bigint NOT NULL
);


ALTER TABLE kasl.privacy_provision_subject OWNER TO migrator;

--
-- Name: privacy_recipient; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.privacy_recipient (
    id bigint NOT NULL,
    revision integer NOT NULL,
    name text NOT NULL,
    contact text,
    purpose text NOT NULL,
    items text NOT NULL,
    recipient_retention text,
    basis_article text NOT NULL,
    basis_item integer,
    legal_basis_note text,
    basis_judgement jsonb,
    basis_reason text NOT NULL,
    consent_source text,
    consent_outside_note text,
    refusal_disadvantage text,
    subject_type text,
    delivery text NOT NULL,
    delivery_reason text NOT NULL,
    overseas boolean NOT NULL,
    access_visibility text NOT NULL,
    hidden_basis text,
    started_on date NOT NULL,
    ended_on date,
    end_reason text,
    created_by_name text NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_by_name text,
    updated_at timestamp with time zone,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT privacy_recipient_basis_ck CHECK ((((basis_article = 'A17_1_1'::text) AND (basis_item IS NULL)) OR ((basis_article = 'A17_1_2'::text) AND (basis_item = ANY (ARRAY[2, 3, 5, 6, 7]))) OR ((basis_article = 'A17_4'::text) AND (basis_item IS NULL)) OR ((basis_article = 'A18_2'::text) AND (basis_item = ANY (ARRAY[1, 2, 3, 5, 6, 7, 8, 9, 10]))))),
    CONSTRAINT privacy_recipient_basis_note_ck CHECK (((char_length(legal_basis_note) >= 1) AND (char_length(legal_basis_note) <= 500))),
    CONSTRAINT privacy_recipient_basis_reason_ck CHECK (((char_length(basis_reason) >= 1) AND (char_length(basis_reason) <= 500))),
    CONSTRAINT privacy_recipient_consent_ck CHECK ((((basis_article = 'A17_1_1'::text) = (consent_source IS NOT NULL)) AND ((consent_source IS NULL) OR (consent_source = ANY (ARRAY['MEMBER_ITEM'::text, 'OUTSIDE'::text]))) AND ((consent_source = 'OUTSIDE'::text) = (consent_outside_note IS NOT NULL)) AND ((consent_source IS DISTINCT FROM 'MEMBER_ITEM'::text) OR (subject_type IS NOT NULL)) AND ((basis_article <> 'A17_1_1'::text) OR ((contact IS NOT NULL) AND (recipient_retention IS NOT NULL))) AND ((basis_article = 'A17_1_1'::text) OR (refusal_disadvantage IS NULL)) AND ((consent_outside_note IS NULL) OR ((char_length(consent_outside_note) >= 1) AND (char_length(consent_outside_note) <= 500))) AND ((refusal_disadvantage IS NULL) OR ((char_length(refusal_disadvantage) >= 1) AND (char_length(refusal_disadvantage) <= 500))))),
    CONSTRAINT privacy_recipient_contact_ck CHECK (((char_length(contact) >= 1) AND (char_length(contact) <= 200))),
    CONSTRAINT privacy_recipient_delivery_ck CHECK (((delivery = ANY (ARRAY['PER_ROUND'::text, 'CONTINUOUS'::text])) AND ((char_length(delivery_reason) >= 1) AND (char_length(delivery_reason) <= 500)))),
    CONSTRAINT privacy_recipient_ended_ck CHECK ((((ended_on IS NULL) OR (ended_on >= started_on)) AND ((ended_on IS NULL) = (end_reason IS NULL)) AND ((end_reason IS NULL) OR ((char_length(end_reason) >= 1) AND (char_length(end_reason) <= 500))))),
    CONSTRAINT privacy_recipient_items_ck CHECK (((char_length(items) >= 1) AND (char_length(items) <= 500))),
    CONSTRAINT privacy_recipient_name_ck CHECK (((char_length(name) >= 1) AND (char_length(name) <= 200))),
    CONSTRAINT privacy_recipient_purpose_ck CHECK (((char_length(purpose) >= 1) AND (char_length(purpose) <= 500))),
    CONSTRAINT privacy_recipient_retention_ck CHECK (((char_length(recipient_retention) >= 1) AND (char_length(recipient_retention) <= 200))),
    CONSTRAINT privacy_recipient_revision_ck CHECK ((revision >= 1)),
    CONSTRAINT privacy_recipient_subject_type_ck CHECK (((char_length(subject_type) >= 1) AND (char_length(subject_type) <= 50))),
    CONSTRAINT privacy_recipient_visibility_ck CHECK (((access_visibility = ANY (ARRAY['SHOWN'::text, 'HIDDEN'::text])) AND ((access_visibility = 'HIDDEN'::text) = (hidden_basis IS NOT NULL)) AND ((hidden_basis IS NULL) OR ((char_length(hidden_basis) >= 1) AND (char_length(hidden_basis) <= 500)))))
);


ALTER TABLE kasl.privacy_recipient OWNER TO migrator;

--
-- Name: privacy_recipient_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.privacy_recipient ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.privacy_recipient_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: privacy_recipient_revision; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.privacy_recipient_revision (
    recipient_id bigint NOT NULL,
    revision integer NOT NULL,
    effective_at timestamp with time zone NOT NULL
);


ALTER TABLE kasl.privacy_recipient_revision OWNER TO migrator;

--
-- Name: privacy_request; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.privacy_request (
    id bigint NOT NULL,
    received_on date NOT NULL,
    channel text NOT NULL,
    kinds text[] NOT NULL,
    requester_relation text NOT NULL,
    request_detail text,
    identity_check text,
    subject_ref text,
    requester_name text,
    requester_contact text,
    requester_key text,
    hold_id bigint,
    due_on date NOT NULL,
    deferred_reason text,
    deferred_notified_on date,
    outcome text,
    refusal_basis text,
    refusal_note text,
    objection_method text,
    action_note text,
    notified_on date,
    notice_method text,
    closed_at timestamp with time zone,
    created_by bigint,
    created_by_name text NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_by_name text,
    updated_at timestamp with time zone,
    version bigint DEFAULT 0 NOT NULL,
    representative_proof text,
    representative_proof_note text,
    unverified_reason text,
    verification_requests jsonb,
    CONSTRAINT privacy_request_action_ck CHECK (((char_length(action_note) >= 1) AND (char_length(action_note) <= 500))),
    CONSTRAINT privacy_request_channel_ck CHECK ((channel = ANY (ARRAY['ONLINE'::text, 'EMAIL'::text, 'PHONE'::text, 'LETTER'::text, 'VISIT'::text, 'OTHER'::text, 'UNRECORDED'::text]))),
    CONSTRAINT privacy_request_contact_ck CHECK (((char_length(requester_contact) >= 1) AND (char_length(requester_contact) <= 200))),
    CONSTRAINT privacy_request_deferred_ck CHECK ((((deferred_reason IS NULL) = (deferred_notified_on IS NULL)) AND ((deferred_reason IS NULL) OR ((char_length(deferred_reason) >= 1) AND (char_length(deferred_reason) <= 500))))),
    CONSTRAINT privacy_request_detail_ck CHECK (((char_length(request_detail) >= 1) AND (char_length(request_detail) <= 1000))),
    CONSTRAINT privacy_request_due_ck CHECK ((due_on > received_on)),
    CONSTRAINT privacy_request_identity_ck CHECK (((char_length(identity_check) >= 1) AND (char_length(identity_check) <= 500))),
    CONSTRAINT privacy_request_identity_decided_ck CHECK (((outcome IS NULL) OR (outcome = 'WITHDRAWN'::text) OR ((outcome = 'UNVERIFIED'::text) AND (jsonb_typeof(verification_requests) = 'array'::text) AND ((jsonb_array_length(verification_requests) >= 1) AND (jsonb_array_length(verification_requests) <= 10))) OR ((outcome <> 'UNVERIFIED'::text) AND (identity_check IS NOT NULL)))),
    CONSTRAINT privacy_request_kinds_ck CHECK ((((cardinality(kinds) >= 1) AND (cardinality(kinds) <= 6)) AND (kinds <@ ARRAY['ACCESS'::text, 'CORRECTION'::text, 'DELETION'::text, 'SUSPENSION'::text, 'CONSENT_WITHDRAWAL'::text, 'OTHER'::text]))),
    CONSTRAINT privacy_request_name_ck CHECK (((char_length(requester_name) >= 1) AND (char_length(requester_name) <= 100))),
    CONSTRAINT privacy_request_notice_ck CHECK ((((notified_on IS NULL) = (closed_at IS NULL)) AND ((notice_method IS NULL) OR ((char_length(notice_method) >= 1) AND (char_length(notice_method) <= 200))) AND ((notified_on IS NULL) OR (notified_on >= received_on)))),
    CONSTRAINT privacy_request_objection_ck CHECK (((char_length(objection_method) >= 1) AND (char_length(objection_method) <= 500))),
    CONSTRAINT privacy_request_outcome_ck CHECK ((outcome = ANY (ARRAY['DONE'::text, 'PARTIAL'::text, 'REFUSED'::text, 'NO_DATA'::text, 'WITHDRAWN'::text, 'UNVERIFIED'::text]))),
    CONSTRAINT privacy_request_proof_ck CHECK ((((representative_proof IS NULL) OR (representative_proof = ANY (ARRAY['POWER_OF_ATTORNEY'::text, 'LEGAL_REPRESENTATION_DOCUMENT'::text, 'OTHER'::text]))) AND ((requester_relation <> 'SELF'::text) OR (representative_proof IS NULL)) AND ((requester_relation <> 'DELEGATE'::text) OR (representative_proof = 'POWER_OF_ATTORNEY'::text)) AND ((outcome IS NULL) OR (outcome = ANY (ARRAY['WITHDRAWN'::text, 'UNVERIFIED'::text])) OR (requester_relation = 'SELF'::text) OR (representative_proof IS NOT NULL)) AND ((representative_proof = 'OTHER'::text) = (representative_proof_note IS NOT NULL)) AND ((representative_proof_note IS NULL) OR ((char_length(representative_proof_note) >= 1) AND (char_length(representative_proof_note) <= 200))))),
    CONSTRAINT privacy_request_refusal_ck CHECK (((outcome = ANY (ARRAY['PARTIAL'::text, 'REFUSED'::text])) = (refusal_basis IS NOT NULL))),
    CONSTRAINT privacy_request_refusal_note_ck CHECK (((char_length(refusal_note) >= 1) AND (char_length(refusal_note) <= 500))),
    CONSTRAINT privacy_request_relation_ck CHECK ((requester_relation = ANY (ARRAY['SELF'::text, 'LEGAL_REPRESENTATIVE'::text, 'OTHER_LEGAL_REPRESENTATIVE'::text, 'DELEGATE'::text]))),
    CONSTRAINT privacy_request_subject_ck CHECK (((char_length(subject_ref) >= 1) AND (char_length(subject_ref) <= 100))),
    CONSTRAINT privacy_request_unverified_ck CHECK ((((unverified_reason IS NULL) OR (unverified_reason = ANY (ARRAY['NO_RESPONSE'::text, 'INSUFFICIENT'::text, 'MISMATCH'::text]))) AND ((NOT (outcome IS DISTINCT FROM 'UNVERIFIED'::text)) = (unverified_reason IS NOT NULL)) AND ((NOT (outcome IS DISTINCT FROM 'UNVERIFIED'::text)) = (verification_requests IS NOT NULL)) AND ((outcome IS DISTINCT FROM 'UNVERIFIED'::text) OR ((objection_method IS NOT NULL) AND (action_note IS NOT NULL) AND (closed_at IS NOT NULL) AND (refusal_basis IS NULL))))),
    CONSTRAINT privacy_request_withdrawn_note_ck CHECK (((outcome IS DISTINCT FROM 'WITHDRAWN'::text) OR (action_note IS NOT NULL)))
);


ALTER TABLE kasl.privacy_request OWNER TO migrator;

--
-- Name: privacy_request_content; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.privacy_request_content (
    id bigint NOT NULL,
    request_id bigint NOT NULL,
    content_type text NOT NULL,
    content_id bigint NOT NULL,
    result text NOT NULL,
    CONSTRAINT privacy_request_content_result_ck CHECK ((result = ANY (ARRAY['ERASED'::text, 'HELD'::text, 'KEPT'::text]))),
    CONSTRAINT privacy_request_content_type_ck CHECK (((char_length(content_type) >= 1) AND (char_length(content_type) <= 50)))
);


ALTER TABLE kasl.privacy_request_content OWNER TO migrator;

--
-- Name: privacy_request_content_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.privacy_request_content ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.privacy_request_content_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: privacy_request_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.privacy_request ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.privacy_request_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: privacy_request_recipient_check; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.privacy_request_recipient_check (
    request_id bigint NOT NULL,
    recipient_id bigint NOT NULL,
    recipient_name text NOT NULL,
    included boolean NOT NULL,
    checked_at timestamp with time zone NOT NULL,
    checked_by_name text NOT NULL,
    CONSTRAINT privacy_request_recipient_check_name_ck CHECK (((char_length(recipient_name) >= 1) AND (char_length(recipient_name) <= 200)))
);


ALTER TABLE kasl.privacy_request_recipient_check OWNER TO migrator;

--
-- Name: privacy_request_subject; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.privacy_request_subject (
    request_id bigint NOT NULL,
    subject_type text NOT NULL,
    subject_id bigint NOT NULL
);


ALTER TABLE kasl.privacy_request_subject OWNER TO migrator;

--
-- Name: privacy_request_unlisted_check; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.privacy_request_unlisted_check (
    request_id bigint NOT NULL,
    provision_id bigint NOT NULL,
    recipient_org text NOT NULL,
    included boolean NOT NULL,
    checked_at timestamp with time zone NOT NULL,
    checked_by_name text NOT NULL,
    CONSTRAINT privacy_request_unlisted_check_recipient_ck CHECK (((char_length(recipient_org) >= 1) AND (char_length(recipient_org) <= 200)))
);


ALTER TABLE kasl.privacy_request_unlisted_check OWNER TO migrator;

--
-- Name: privacy_request_withdrawn; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.privacy_request_withdrawn (
    request_id bigint NOT NULL,
    choice text,
    reason text,
    decided_at timestamp with time zone,
    CONSTRAINT privacy_request_withdrawn_choice_ck CHECK ((choice = ANY (ARRAY['IDENTIFIABLE'::text, 'UNVERIFIED'::text, 'KEEP'::text]))),
    CONSTRAINT privacy_request_withdrawn_decided_ck CHECK ((((choice IS NULL) = (reason IS NULL)) AND ((choice IS NULL) = (decided_at IS NULL)))),
    CONSTRAINT privacy_request_withdrawn_reason_ck CHECK (((char_length(reason) >= 1) AND (char_length(reason) <= 500)))
);


ALTER TABLE kasl.privacy_request_withdrawn OWNER TO migrator;

--
-- Name: rate_limit; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.rate_limit (
    kind text NOT NULL,
    client_key text NOT NULL,
    window_start timestamp with time zone NOT NULL,
    count integer NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    CONSTRAINT rate_limit_count_ck CHECK ((count >= 0))
);


ALTER TABLE kasl.rate_limit OWNER TO migrator;

--
-- Name: redirect; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.redirect (
    id bigint NOT NULL,
    old_path text NOT NULL,
    new_path text NOT NULL,
    prefix boolean DEFAULT false NOT NULL,
    source text NOT NULL,
    note text,
    created_by bigint,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT redirect_new_path_ck CHECK (((new_path ~~ '/%'::text) AND (new_path !~~ '//%'::text))),
    CONSTRAINT redirect_not_self_ck CHECK ((old_path <> new_path)),
    CONSTRAINT redirect_old_path_ck CHECK (((old_path ~~ '/_%'::text) AND (old_path !~~ '//%'::text)))
);


ALTER TABLE kasl.redirect OWNER TO migrator;

--
-- Name: redirect_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.redirect ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.redirect_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: replay_run; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.replay_run (
    id bigint NOT NULL,
    since timestamp with time zone NOT NULL,
    completed_at timestamp with time zone NOT NULL
);


ALTER TABLE kasl.replay_run OWNER TO migrator;

--
-- Name: replay_run_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.replay_run ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.replay_run_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: report; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.report (
    id bigint NOT NULL,
    target_type text NOT NULL,
    target_id bigint NOT NULL,
    reason text NOT NULL,
    detail text,
    reporter_member_id bigint,
    reporter_ip_hash text,
    status text NOT NULL,
    auto_blocked boolean DEFAULT false NOT NULL,
    measure_until timestamp with time zone,
    handled_by bigint,
    handled_by_name text,
    handled_at timestamp with time zone,
    handle_note text,
    created_at timestamp with time zone NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    illegal_kinds text[],
    location text,
    agency_name text,
    agency_channel text,
    formal_at timestamp with time zone,
    formal_token_hash text,
    formal_token_expires_at timestamp with time zone,
    measure_started_at timestamp with time zone,
    review_requested_on date,
    review_replied_on date,
    review_result text,
    review_reason text,
    auto_block_skipped text,
    personal_channel text,
    delete_requested_at timestamp with time zone,
    delete_request_cause text,
    investigator_reported_on date,
    investigator_agency text,
    investigator_receipt text,
    legal_request_id bigint,
    illegal_marked_at timestamp with time zone,
    author_hide_notice text,
    author_release_notice text,
    illegal boolean GENERATED ALWAYS AS (((reason = 'ILLEGAL_FILMING'::text) OR (illegal_marked_at IS NOT NULL))) STORED,
    CONSTRAINT report_agency_ck CHECK ((((agency_name IS NULL) = (agency_channel IS NULL)) AND ((agency_name IS NULL) OR (char_length(agency_name) <= 100)) AND ((agency_channel IS NULL) OR (agency_channel = ANY (ARRAY['EMAIL'::text, 'DOCUMENT'::text, 'PHONE'::text, 'OTHER'::text]))))),
    CONSTRAINT report_author_notice_ck CHECK ((((author_hide_notice IS NULL) OR (author_hide_notice = ANY (ARRAY['SENT'::text, 'NO_ADDRESS'::text, 'NOT_SENT'::text]))) AND ((author_release_notice IS NULL) OR (author_release_notice = ANY (ARRAY['SENT'::text, 'NO_ADDRESS'::text, 'NOT_SENT'::text]))))),
    CONSTRAINT report_detail_ck CHECK (((detail IS NULL) OR (char_length(detail) <= 1000))),
    CONSTRAINT report_illegal_kinds_ck CHECK (((illegal_kinds IS NULL) OR (((cardinality(illegal_kinds) >= 1) AND (cardinality(illegal_kinds) <= 5)) AND (illegal_kinds <@ ARRAY['NONCONSENSUAL_FILMING'::text, 'NONCONSENSUAL_DISTRIBUTION'::text, 'SYNTHETIC_MEDIA'::text, 'SYNTHETIC_MEDIA_DISTRIBUTION'::text, 'CHILD_SEXUAL_EXPLOITATION'::text])))),
    CONSTRAINT report_illegal_kinds_reason_ck CHECK (((illegal_kinds IS NULL) OR (reason = 'ILLEGAL_FILMING'::text) OR (illegal_marked_at IS NOT NULL))),
    CONSTRAINT report_illegal_mark_ck CHECK (((illegal_marked_at IS NULL) OR ((reason <> 'ILLEGAL_FILMING'::text) AND (illegal_kinds IS NOT NULL)))),
    CONSTRAINT report_investigator_agency_ck CHECK (((investigator_agency IS NULL) OR (((char_length(investigator_agency) >= 1) AND (char_length(investigator_agency) <= 200)) AND (investigator_reported_on IS NOT NULL)))),
    CONSTRAINT report_investigator_receipt_ck CHECK (((investigator_receipt IS NULL) OR (((char_length(investigator_receipt) >= 1) AND (char_length(investigator_receipt) <= 100)) AND (investigator_agency IS NOT NULL)))),
    CONSTRAINT report_location_ck CHECK (((location IS NULL) OR (char_length(location) <= 2000))),
    CONSTRAINT report_reason_ck CHECK ((reason = ANY (ARRAY['RIGHTS_INFRINGEMENT'::text, 'ILLEGAL_FILMING'::text, 'ILLEGAL_CONTENT'::text, 'SPAM'::text, 'ABUSE'::text, 'OTHER'::text]))),
    CONSTRAINT report_review_ck CHECK ((((review_result IS NULL) OR (review_result = ANY (ARRAY['APPLICABLE'::text, 'NOT_APPLICABLE'::text, 'NOT_REVIEWED'::text]))) AND ((review_replied_on IS NULL) OR (review_requested_on IS NOT NULL)) AND ((review_result IS NULL) = (review_replied_on IS NULL)) AND ((review_reason IS NOT NULL) = (NOT (review_result IS DISTINCT FROM 'NOT_REVIEWED'::text))))),
    CONSTRAINT report_status_ck CHECK ((status = ANY (ARRAY['OPEN'::text, 'BLOCKED'::text, 'REMOVED'::text, 'DISMISSED'::text, 'RESTORED'::text])))
);


ALTER TABLE kasl.report OWNER TO migrator;

--
-- Name: report_contact; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.report_contact (
    report_id bigint NOT NULL,
    kind text NOT NULL,
    sealed text NOT NULL,
    locale text NOT NULL,
    consent_version text NOT NULL,
    consented_at timestamp with time zone NOT NULL,
    notice_due_on date,
    notice_extended_until date,
    notice_extension_reason text,
    notice_extended_at timestamp with time zone,
    result_notified_at timestamp with time zone,
    retain_until timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT report_contact_extension_ck CHECK ((((notice_extended_until IS NULL) = (notice_extension_reason IS NULL)) AND ((notice_extension_reason IS NULL) OR (char_length(notice_extension_reason) <= 500)))),
    CONSTRAINT report_contact_kind_ck CHECK ((kind = ANY (ARRAY['ILLEGAL_FILMING_FORMAL'::text, 'RIGHTS_EMAIL'::text]))),
    CONSTRAINT report_contact_notice_ck CHECK (((kind = 'ILLEGAL_FILMING_FORMAL'::text) = (notice_due_on IS NOT NULL)))
);


ALTER TABLE kasl.report_contact OWNER TO migrator;

--
-- Name: report_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.report ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.report_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: retention_hold; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.retention_hold (
    id bigint NOT NULL,
    target_type text NOT NULL,
    target_id bigint NOT NULL,
    period_from date,
    period_to date,
    reason text NOT NULL,
    reference text,
    expires_on date NOT NULL,
    created_by bigint,
    created_by_name text NOT NULL,
    created_at timestamp with time zone NOT NULL,
    extended_at timestamp with time zone,
    released_at timestamp with time zone,
    released_by_name text,
    updated_at timestamp with time zone NOT NULL,
    version bigint DEFAULT 0 NOT NULL,
    basis text DEFAULT 'OTHER'::text NOT NULL,
    reason_type text,
    legal_basis text,
    issued_on date,
    secrecy boolean,
    notice_answer text,
    notice_permitted boolean DEFAULT false NOT NULL,
    notice_record text,
    notice_sent_at timestamp with time zone,
    notice_sent_by_name text,
    consent_items text[] DEFAULT '{}'::text[] NOT NULL,
    log_from timestamp with time zone,
    log_to timestamp with time zone,
    log_ip text,
    scope text,
    access_handling text,
    investigator_notice_plan text,
    release_contact_requested boolean DEFAULT false NOT NULL,
    disclosure text,
    consent_notice text,
    choice_reason text,
    agency_notified_on date,
    agency_notice_note text,
    CONSTRAINT retention_hold_access_handling_ck CHECK (((char_length(access_handling) >= 1) AND (char_length(access_handling) <= 500))),
    CONSTRAINT retention_hold_agency_notice_ck CHECK ((((agency_notice_note IS NULL) OR (agency_notified_on IS NOT NULL)) AND ((agency_notice_note IS NULL) OR ((char_length(agency_notice_note) >= 1) AND (char_length(agency_notice_note) <= 500))) AND ((agency_notified_on IS NULL) OR (basis = 'STATUTORY'::text)))),
    CONSTRAINT retention_hold_basis_ck CHECK ((basis = ANY (ARRAY['COURT_ORDER'::text, 'STATUTORY'::text, 'OTHER'::text]))),
    CONSTRAINT retention_hold_choice_reason_ck CHECK (((char_length(choice_reason) >= 1) AND (char_length(choice_reason) <= 500))),
    CONSTRAINT retention_hold_consent_items_ck CHECK ((consent_items <@ ARRAY['MARKETING'::text, 'SENSITIVE'::text, 'OPTIONAL'::text])),
    CONSTRAINT retention_hold_consent_notice_ck CHECK ((consent_notice = ANY (ARRAY['NONE'::text, 'GENERIC'::text]))),
    CONSTRAINT retention_hold_disclosure_ck CHECK ((disclosure = ANY (ARRAY['HIDE_WHILE_HELD'::text, 'HIDE_AFTER_RELEASE'::text, 'NOTIFY'::text]))),
    CONSTRAINT retention_hold_investigator_notice_plan_ck CHECK (((char_length(investigator_notice_plan) >= 1) AND (char_length(investigator_notice_plan) <= 200))),
    CONSTRAINT retention_hold_legal_basis_ck CHECK (((char_length(legal_basis) >= 1) AND (char_length(legal_basis) <= 200))),
    CONSTRAINT retention_hold_log_ip_ck CHECK ((log_ip ~ '^[0-9A-Fa-f:.]{2,45}$'::text)),
    CONSTRAINT retention_hold_log_range_ck CHECK ((((log_from IS NULL) = (log_to IS NULL)) AND ((log_to IS NULL) OR (log_from < log_to)))),
    CONSTRAINT retention_hold_notice_answer_ck CHECK (((char_length(notice_answer) >= 1) AND (char_length(notice_answer) <= 500))),
    CONSTRAINT retention_hold_notice_record_ck CHECK (((char_length(notice_record) >= 1) AND (char_length(notice_record) <= 500))),
    CONSTRAINT retention_hold_period_ck CHECK (((period_from IS NULL) OR (period_to IS NULL) OR (period_from <= period_to))),
    CONSTRAINT retention_hold_reason_ck CHECK (((char_length(reason) >= 1) AND (char_length(reason) <= 500))),
    CONSTRAINT retention_hold_reason_type_ck CHECK ((reason_type = ANY (ARRAY['INVESTIGATION'::text, 'LITIGATION'::text, 'MEDIATION_COMPLAINT'::text, 'RIGHTS_INFRINGEMENT'::text]))),
    CONSTRAINT retention_hold_reference_ck CHECK (((reference IS NULL) OR ((char_length(reference) >= 1) AND (char_length(reference) <= 200)))),
    CONSTRAINT retention_hold_release_ck CHECK (((released_at IS NULL) = (released_by_name IS NULL))),
    CONSTRAINT retention_hold_scope_ck CHECK (((char_length(scope) >= 1) AND (char_length(scope) <= 500))),
    CONSTRAINT retention_hold_type_ck CHECK ((target_type ~ '^[a-z][a-z0-9-]{0,49}$'::text))
);


ALTER TABLE kasl.retention_hold OWNER TO migrator;

--
-- Name: retention_hold_grace; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.retention_hold_grace (
    id boolean DEFAULT true NOT NULL,
    reopened_on date,
    CONSTRAINT retention_hold_grace_single_ck CHECK (id)
);


ALTER TABLE kasl.retention_hold_grace OWNER TO migrator;

--
-- Name: retention_hold_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.retention_hold ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.retention_hold_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: retention_setting_applied; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.retention_setting_applied (
    name text NOT NULL,
    value text,
    applied_at timestamp with time zone NOT NULL,
    CONSTRAINT retention_setting_applied_name_ck CHECK (((char_length(name) >= 1) AND (char_length(name) <= 100))),
    CONSTRAINT retention_setting_applied_value_ck CHECK (((value IS NULL) OR (char_length(value) <= 300)))
);


ALTER TABLE kasl.retention_setting_applied OWNER TO migrator;

--
-- Name: scheduled_publish_failure; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.scheduled_publish_failure (
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    failed_at timestamp with time zone NOT NULL,
    image_count integer NOT NULL
);


ALTER TABLE kasl.scheduled_publish_failure OWNER TO migrator;

--
-- Name: schema_history; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.schema_history (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


ALTER TABLE kasl.schema_history OWNER TO migrator;

--
-- Name: schema_history_ai; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.schema_history_ai (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


ALTER TABLE kasl.schema_history_ai OWNER TO migrator;

--
-- Name: schema_history_board; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.schema_history_board (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


ALTER TABLE kasl.schema_history_board OWNER TO migrator;

--
-- Name: schema_history_comment; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.schema_history_comment (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


ALTER TABLE kasl.schema_history_comment OWNER TO migrator;

--
-- Name: schema_history_comment_member; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.schema_history_comment_member (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


ALTER TABLE kasl.schema_history_comment_member OWNER TO migrator;

--
-- Name: schema_history_member; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.schema_history_member (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


ALTER TABLE kasl.schema_history_member OWNER TO migrator;

--
-- Name: schema_history_moderation; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.schema_history_moderation (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


ALTER TABLE kasl.schema_history_moderation OWNER TO migrator;

--
-- Name: setting; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.setting (
    key text NOT NULL,
    locale text DEFAULT ''::text NOT NULL,
    value jsonb NOT NULL,
    updated_by bigint,
    updated_at timestamp with time zone NOT NULL,
    version bigint DEFAULT 0 NOT NULL
);


ALTER TABLE kasl.setting OWNER TO migrator;

--
-- Name: shedlock; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.shedlock (
    name character varying(64) NOT NULL,
    lock_until timestamp without time zone NOT NULL,
    locked_at timestamp without time zone NOT NULL,
    locked_by character varying(255) NOT NULL
);


ALTER TABLE kasl.shedlock OWNER TO migrator;

--
-- Name: site_holiday; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.site_holiday (
    id bigint NOT NULL,
    holiday_on date NOT NULL,
    kind text NOT NULL,
    source text NOT NULL,
    rule_key text,
    name text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by_id bigint,
    created_by_name text,
    CONSTRAINT site_holiday_kind_ck CHECK ((kind = ANY (ARRAY['PUBLIC'::text, 'SUBSTITUTE'::text, 'ELECTION'::text, 'TEMPORARY'::text, 'ORGANIZATION'::text]))),
    CONSTRAINT site_holiday_name_ck CHECK (((name IS NULL) OR ((char_length(name) >= 1) AND (char_length(name) <= 100)))),
    CONSTRAINT site_holiday_source_ck CHECK ((((source = 'KASL'::text) AND (kind = ANY (ARRAY['PUBLIC'::text, 'SUBSTITUTE'::text, 'ELECTION'::text])) AND (rule_key IS NOT NULL) AND (name IS NULL) AND (created_by_id IS NULL) AND (created_by_name IS NULL)) OR ((source = 'ADMIN'::text) AND (kind = ANY (ARRAY['ELECTION'::text, 'TEMPORARY'::text, 'ORGANIZATION'::text])) AND (rule_key IS NULL) AND (name IS NOT NULL) AND (created_by_id IS NOT NULL) AND (created_by_name IS NOT NULL))))
);


ALTER TABLE kasl.site_holiday OWNER TO migrator;

--
-- Name: site_holiday_check; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.site_holiday_check (
    holiday_year integer NOT NULL,
    checked_at timestamp with time zone DEFAULT now() NOT NULL,
    checked_by_id bigint NOT NULL,
    checked_by_name text NOT NULL
);


ALTER TABLE kasl.site_holiday_check OWNER TO migrator;

--
-- Name: site_holiday_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.site_holiday ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.site_holiday_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: spring_session; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.spring_session (
    primary_id character(36) NOT NULL,
    session_id character(36) NOT NULL,
    creation_time bigint NOT NULL,
    last_access_time bigint NOT NULL,
    max_inactive_interval integer NOT NULL,
    expiry_time bigint NOT NULL,
    principal_name character varying(100)
);


ALTER TABLE kasl.spring_session OWNER TO migrator;

--
-- Name: spring_session_attributes; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.spring_session_attributes (
    session_primary_id character(36) NOT NULL,
    attribute_name character varying(200) NOT NULL,
    attribute_bytes bytea NOT NULL
);


ALTER TABLE kasl.spring_session_attributes OWNER TO migrator;

--
-- Name: trash_retention_restart; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.trash_retention_restart (
    id boolean DEFAULT true NOT NULL,
    restarted_at timestamp with time zone NOT NULL,
    CONSTRAINT trash_retention_restart_single_ck CHECK (id)
);


ALTER TABLE kasl.trash_retention_restart OWNER TO migrator;

--
-- Name: view_count; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.view_count (
    owner_type text NOT NULL,
    owner_id bigint NOT NULL,
    count bigint NOT NULL,
    CONSTRAINT view_count_count_ck CHECK ((count >= 0))
);


ALTER TABLE kasl.view_count OWNER TO migrator;

--
-- Name: work_hours; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.work_hours (
    id bigint NOT NULL,
    effective_from timestamp with time zone NOT NULL,
    enabled boolean NOT NULL,
    holidays_off boolean NOT NULL,
    reason text,
    source text NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by_id bigint,
    created_by_name text,
    CONSTRAINT work_hours_reason_ck CHECK (((enabled AND (reason IS NULL)) OR ((NOT enabled) AND ((char_length(reason) >= 1) AND (char_length(reason) <= 500))))),
    CONSTRAINT work_hours_source_ck CHECK ((((source = 'CONFIG'::text) AND (created_by_id IS NULL) AND (created_by_name IS NULL)) OR ((source = 'ADMIN'::text) AND (created_by_id IS NOT NULL) AND (created_by_name IS NOT NULL))))
);


ALTER TABLE kasl.work_hours OWNER TO migrator;

--
-- Name: work_hours_day; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.work_hours_day (
    work_hours_id bigint NOT NULL,
    day_of_week integer NOT NULL,
    start_minute integer NOT NULL,
    end_minute integer NOT NULL,
    CONSTRAINT work_hours_day_dow_ck CHECK (((day_of_week >= 1) AND (day_of_week <= 7))),
    CONSTRAINT work_hours_day_range_ck CHECK (((start_minute >= 0) AND (end_minute <= 1440) AND (start_minute < end_minute)))
);


ALTER TABLE kasl.work_hours_day OWNER TO migrator;

--
-- Name: work_hours_exemption; Type: TABLE; Schema: kasl; Owner: migrator
--

CREATE TABLE kasl.work_hours_exemption (
    id bigint NOT NULL,
    admin_user_id bigint NOT NULL,
    admin_name text NOT NULL,
    reason text NOT NULL,
    started_at timestamp with time zone NOT NULL,
    started_by_id bigint NOT NULL,
    started_by_name text NOT NULL,
    ended_at timestamp with time zone,
    ended_by_id bigint,
    ended_by_name text,
    CONSTRAINT work_hours_exemption_end_ck CHECK ((((ended_at IS NULL) AND (ended_by_id IS NULL) AND (ended_by_name IS NULL)) OR ((ended_at IS NOT NULL) AND (ended_by_id IS NOT NULL) AND (ended_by_name IS NOT NULL) AND (ended_at >= started_at)))),
    CONSTRAINT work_hours_exemption_reason_ck CHECK (((char_length(reason) >= 1) AND (char_length(reason) <= 500)))
);


ALTER TABLE kasl.work_hours_exemption OWNER TO migrator;

--
-- Name: work_hours_exemption_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.work_hours_exemption ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.work_hours_exemption_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: work_hours_id_seq; Type: SEQUENCE; Schema: kasl; Owner: migrator
--

ALTER TABLE kasl.work_hours ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl.work_hours_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: access_review; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.access_review (
    id bigint NOT NULL,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    reviewed_at timestamp with time zone NOT NULL,
    reviewer_id bigint NOT NULL,
    reviewer_name text NOT NULL,
    reviewer_role text NOT NULL,
    period_from timestamp with time zone NOT NULL,
    period_to timestamp with time zone NOT NULL,
    opinion text NOT NULL,
    server_access_checked boolean NOT NULL,
    anomalies jsonb NOT NULL,
    actions jsonb NOT NULL,
    CONSTRAINT access_review_period_ck CHECK ((period_from < period_to))
);


ALTER TABLE kasl_audit.access_review OWNER TO migrator;

--
-- Name: access_review_id_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.access_review ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.access_review_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: account_review; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.account_review (
    id bigint NOT NULL,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    reviewed_at timestamp with time zone NOT NULL,
    reviewer_id bigint NOT NULL,
    reviewer_name text NOT NULL,
    reviewer_role text NOT NULL,
    opinion text,
    kept_count integer NOT NULL,
    changed_count integer NOT NULL,
    suspended_count integer NOT NULL
);


ALTER TABLE kasl_audit.account_review OWNER TO migrator;

--
-- Name: account_review_id_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.account_review ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.account_review_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: account_review_item; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.account_review_item (
    id bigint NOT NULL,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    account_review_id bigint NOT NULL,
    admin_user_id bigint NOT NULL,
    username text NOT NULL,
    display_name text NOT NULL,
    role_name text NOT NULL,
    decision text NOT NULL,
    new_role_name text,
    reason text NOT NULL,
    CONSTRAINT account_review_item_decision_ck CHECK ((decision = ANY (ARRAY['KEEP'::text, 'CHANGE_ROLE'::text, 'SUSPEND'::text])))
);


ALTER TABLE kasl_audit.account_review_item OWNER TO migrator;

--
-- Name: account_review_item_id_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.account_review_item ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.account_review_item_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: audit_check; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.audit_check (
    id bigint NOT NULL,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    audit_log_id bigint NOT NULL,
    kind text NOT NULL,
    verdict text,
    note text NOT NULL,
    follow_ups text[] DEFAULT '{}'::text[] NOT NULL,
    follow_up_other text,
    request_id bigint,
    subject_admin_id bigint,
    subject_admin_name text,
    recorded_by_id bigint NOT NULL,
    recorded_by_name text NOT NULL,
    recorded_by_role text NOT NULL,
    CONSTRAINT audit_check_follow_up_other_ck CHECK (((char_length(follow_up_other) >= 1) AND (char_length(follow_up_other) <= 500))),
    CONSTRAINT audit_check_kind_ck CHECK ((kind = ANY (ARRAY['RESULT'::text, 'REQUEST'::text, 'EXPLANATION'::text]))),
    CONSTRAINT audit_check_note_ck CHECK (((char_length(note) >= 1) AND (char_length(note) <= 4000))),
    CONSTRAINT audit_check_request_kind_ck CHECK (((kind = 'EXPLANATION'::text) = (request_id IS NOT NULL))),
    CONSTRAINT audit_check_subject_kind_ck CHECK (((kind = 'REQUEST'::text) = (subject_admin_id IS NOT NULL))),
    CONSTRAINT audit_check_verdict_ck CHECK ((verdict = ANY (ARRAY['LEGITIMATE'::text, 'MISTAKE'::text, 'IMPROPER'::text, 'INVESTIGATING'::text]))),
    CONSTRAINT audit_check_verdict_kind_ck CHECK (((kind = 'RESULT'::text) = (verdict IS NOT NULL)))
);


ALTER TABLE kasl_audit.audit_check OWNER TO migrator;

--
-- Name: audit_check_id_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.audit_check ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.audit_check_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: audit_log; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.audit_log (
    id bigint NOT NULL,
    occurred_at timestamp with time zone DEFAULT now() NOT NULL,
    actor_type text NOT NULL,
    actor_id bigint,
    actor_name text,
    channel text NOT NULL,
    action text NOT NULL,
    target_type text,
    target_id text,
    target_label text,
    subject_ref text,
    detail jsonb,
    ip inet,
    user_agent text,
    CONSTRAINT audit_log_actor_type_ck CHECK ((actor_type = ANY (ARRAY['ADMIN'::text, 'MEMBER'::text, 'SYSTEM'::text]))),
    CONSTRAINT audit_log_channel_ck CHECK ((channel = ANY (ARRAY['UI'::text, 'AI_ASSISTANT'::text, 'SYSTEM'::text])))
);


ALTER TABLE kasl_audit.audit_log OWNER TO migrator;

--
-- Name: audit_log_id_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.audit_log ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.audit_log_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: audit_seal; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.audit_seal (
    seq bigint NOT NULL,
    from_id bigint NOT NULL,
    to_id bigint NOT NULL,
    row_count bigint NOT NULL,
    hash bytea NOT NULL,
    format_version integer NOT NULL,
    sealed_at timestamp with time zone DEFAULT now() NOT NULL,
    purged_at timestamp with time zone,
    CONSTRAINT audit_seal_range_ck CHECK ((from_id <= to_id)),
    CONSTRAINT audit_seal_row_count_ck CHECK ((row_count >= 0))
);


ALTER TABLE kasl_audit.audit_seal OWNER TO migrator;

--
-- Name: audit_seal_seq_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.audit_seal ALTER COLUMN seq ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.audit_seal_seq_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: dormant_account_keep; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.dormant_account_keep (
    id bigint NOT NULL,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    decided_at timestamp with time zone NOT NULL,
    admin_user_id bigint NOT NULL,
    username text NOT NULL,
    display_name text NOT NULL,
    role_name text NOT NULL,
    reason text NOT NULL,
    next_notice_at timestamp with time zone NOT NULL,
    decided_by_id bigint NOT NULL,
    decided_by_name text NOT NULL,
    decided_by_role text NOT NULL
);


ALTER TABLE kasl_audit.dormant_account_keep OWNER TO migrator;

--
-- Name: dormant_account_keep_id_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.dormant_account_keep ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.dormant_account_keep_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: malware_scan_log; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.malware_scan_log (
    id bigint NOT NULL,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    kind text NOT NULL,
    started_at timestamp with time zone,
    finished_at timestamp with time zone NOT NULL,
    result text NOT NULL,
    signature_version text,
    scanned_files bigint,
    detections integer,
    CONSTRAINT malware_scan_log_kind_ck CHECK ((kind = ANY (ARRAY['FULL_SCAN'::text, 'SIGNATURE_UPDATE'::text]))),
    CONSTRAINT malware_scan_log_result_ck CHECK ((result = ANY (ARRAY['OK'::text, 'FAILED'::text, 'REJECTED'::text])))
);


ALTER TABLE kasl_audit.malware_scan_log OWNER TO migrator;

--
-- Name: malware_scan_log_id_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.malware_scan_log ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.malware_scan_log_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: plan_review; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.plan_review (
    id bigint NOT NULL,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    reviewed_at timestamp with time zone NOT NULL,
    reviewer_id bigint NOT NULL,
    reviewer_name text NOT NULL,
    reviewer_role text NOT NULL,
    reviewed_on date NOT NULL,
    plan_version integer NOT NULL,
    summary text,
    checklist_revision text NOT NULL,
    CONSTRAINT plan_review_summary_ck CHECK (((char_length(summary) >= 1) AND (char_length(summary) <= 2000)))
);


ALTER TABLE kasl_audit.plan_review OWNER TO migrator;

--
-- Name: plan_review_action; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.plan_review_action (
    id bigint NOT NULL,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    plan_review_item_id bigint NOT NULL,
    kind text NOT NULL,
    done_on date,
    done_by text,
    note text NOT NULL,
    evidence text,
    new_due_on date,
    recorded_by_id bigint NOT NULL,
    recorded_by_name text NOT NULL,
    recorded_by_role text NOT NULL,
    CONSTRAINT plan_review_action_done_by_ck CHECK (((char_length(done_by) >= 1) AND (char_length(done_by) <= 100))),
    CONSTRAINT plan_review_action_done_on_ck CHECK (((kind = 'DONE'::text) = (done_on IS NOT NULL))),
    CONSTRAINT plan_review_action_done_only_ck CHECK (((kind = 'DONE'::text) OR ((done_by IS NULL) AND (evidence IS NULL)))),
    CONSTRAINT plan_review_action_evidence_ck CHECK (((char_length(evidence) >= 1) AND (char_length(evidence) <= 1000))),
    CONSTRAINT plan_review_action_kind_ck CHECK ((kind = ANY (ARRAY['DONE'::text, 'DUE_CHANGED'::text, 'REOPENED'::text]))),
    CONSTRAINT plan_review_action_new_due_ck CHECK (((kind = 'DUE_CHANGED'::text) = (new_due_on IS NOT NULL))),
    CONSTRAINT plan_review_action_note_ck CHECK (((char_length(note) >= 1) AND (char_length(note) <= 2000)))
);


ALTER TABLE kasl_audit.plan_review_action OWNER TO migrator;

--
-- Name: plan_review_action_id_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.plan_review_action ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.plan_review_action_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: plan_review_id_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.plan_review ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.plan_review_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: plan_review_item; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.plan_review_item (
    id bigint NOT NULL,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    plan_review_id bigint NOT NULL,
    item_key text NOT NULL,
    item_no integer NOT NULL,
    item_title text NOT NULL,
    basis text NOT NULL,
    status text NOT NULL,
    memo text,
    action text,
    action_due_on date,
    group_key text NOT NULL,
    check_key text NOT NULL,
    check_text text NOT NULL,
    CONSTRAINT plan_review_item_action_ck CHECK (((status = 'INSUFFICIENT'::text) = (action IS NOT NULL))),
    CONSTRAINT plan_review_item_action_length_ck CHECK (((char_length(action) >= 1) AND (char_length(action) <= 1000))),
    CONSTRAINT plan_review_item_due_ck CHECK (((status = 'INSUFFICIENT'::text) = (action_due_on IS NOT NULL))),
    CONSTRAINT plan_review_item_memo_ck CHECK (((status = 'COMPLIANT'::text) OR (memo IS NOT NULL))),
    CONSTRAINT plan_review_item_memo_length_ck CHECK (((char_length(memo) >= 1) AND (char_length(memo) <= 1000))),
    CONSTRAINT plan_review_item_status_ck CHECK ((status = ANY (ARRAY['COMPLIANT'::text, 'INSUFFICIENT'::text, 'NOT_APPLICABLE'::text])))
);


ALTER TABLE kasl_audit.plan_review_item OWNER TO migrator;

--
-- Name: plan_review_item_id_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.plan_review_item ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.plan_review_item_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: privacy_training; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.privacy_training (
    id bigint NOT NULL,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    trained_on date NOT NULL,
    other_audience text,
    summary text NOT NULL,
    recorded_by_id bigint NOT NULL,
    recorded_by_name text NOT NULL,
    recorded_by_role text NOT NULL,
    CONSTRAINT privacy_training_other_audience_ck CHECK (((char_length(other_audience) >= 1) AND (char_length(other_audience) <= 500)))
);


ALTER TABLE kasl_audit.privacy_training OWNER TO migrator;

--
-- Name: privacy_training_attendee; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.privacy_training_attendee (
    id bigint NOT NULL,
    privacy_training_id bigint NOT NULL,
    admin_user_id bigint NOT NULL,
    display_name text NOT NULL
);


ALTER TABLE kasl_audit.privacy_training_attendee OWNER TO migrator;

--
-- Name: privacy_training_attendee_id_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.privacy_training_attendee ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.privacy_training_attendee_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: privacy_training_id_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.privacy_training ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.privacy_training_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: scale_duty_check; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.scale_duty_check (
    id bigint NOT NULL,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    duty text NOT NULL,
    status text NOT NULL,
    checked_on date NOT NULL,
    recorded_by_id bigint NOT NULL,
    recorded_by_name text NOT NULL,
    recorded_by_role text NOT NULL,
    CONSTRAINT scale_duty_check_duty_ck CHECK ((duty = ANY (ARRAY['DAMAGE_GUARANTEE'::text, 'CISO'::text]))),
    CONSTRAINT scale_duty_check_status_ck CHECK ((status = ANY (ARRAY['DONE'::text, 'NOT_YET'::text])))
);


ALTER TABLE kasl_audit.scale_duty_check OWNER TO migrator;

--
-- Name: scale_duty_check_id_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.scale_duty_check ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.scale_duty_check_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: usage_notice; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.usage_notice (
    id bigint NOT NULL,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    noticed_on date NOT NULL,
    method text NOT NULL,
    channel text,
    recipient_count integer NOT NULL,
    summary text NOT NULL,
    recorded_by_id bigint NOT NULL,
    recorded_by_name text NOT NULL,
    recorded_by_role text NOT NULL,
    mail_batch_id bigint,
    CONSTRAINT usage_notice_channel_ck CHECK (((char_length(channel) >= 1) AND (char_length(channel) <= 50))),
    CONSTRAINT usage_notice_method_ck CHECK ((method = ANY (ARRAY['WRITTEN'::text, 'EMAIL'::text, 'PHONE'::text, 'SMS'::text, 'POPUP'::text, 'OTHER'::text]))),
    CONSTRAINT usage_notice_recipient_count_ck CHECK ((recipient_count >= 0)),
    CONSTRAINT usage_notice_summary_ck CHECK (((char_length(summary) >= 1) AND (char_length(summary) <= 4000)))
);


ALTER TABLE kasl_audit.usage_notice OWNER TO migrator;

--
-- Name: usage_notice_id_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.usage_notice ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.usage_notice_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: usage_notice_target; Type: TABLE; Schema: kasl_audit; Owner: migrator
--

CREATE TABLE kasl_audit.usage_notice_target (
    id bigint NOT NULL,
    recorded_at timestamp with time zone DEFAULT now() NOT NULL,
    for_year integer NOT NULL,
    target text NOT NULL,
    counted_total bigint NOT NULL,
    recorded_by_id bigint NOT NULL,
    recorded_by_name text NOT NULL,
    recorded_by_role text NOT NULL,
    CONSTRAINT usage_notice_target_counted_total_ck CHECK ((counted_total >= 0)),
    CONSTRAINT usage_notice_target_target_ck CHECK ((target = ANY (ARRAY['TARGET'::text, 'NOT_TARGET'::text])))
);


ALTER TABLE kasl_audit.usage_notice_target OWNER TO migrator;

--
-- Name: usage_notice_target_id_seq; Type: SEQUENCE; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE kasl_audit.usage_notice_target ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_audit.usage_notice_target_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: hold_snapshot; Type: TABLE; Schema: kasl_retained; Owner: migrator
--

CREATE TABLE kasl_retained.hold_snapshot (
    id bigint NOT NULL,
    hold_id bigint NOT NULL,
    target_type text NOT NULL,
    target_id bigint NOT NULL,
    via text NOT NULL,
    member_id bigint,
    written_at timestamp with time zone,
    fields jsonb NOT NULL,
    restricted boolean DEFAULT false NOT NULL,
    captured_at timestamp with time zone NOT NULL,
    text_key_name text,
    text_wrapped_key text,
    CONSTRAINT hold_snapshot_fields_ck CHECK ((jsonb_typeof(fields) = 'array'::text)),
    CONSTRAINT hold_snapshot_text_key_ck CHECK (((text_key_name IS NULL) = (text_wrapped_key IS NULL))),
    CONSTRAINT hold_snapshot_type_ck CHECK (((char_length(target_type) >= 1) AND (char_length(target_type) <= 50))),
    CONSTRAINT hold_snapshot_via_ck CHECK ((via = ANY (ARRAY['DIRECT'::text, 'MEMBER'::text])))
);


ALTER TABLE kasl_retained.hold_snapshot OWNER TO migrator;

--
-- Name: hold_snapshot_file; Type: TABLE; Schema: kasl_retained; Owner: migrator
--

CREATE TABLE kasl_retained.hold_snapshot_file (
    id bigint NOT NULL,
    snapshot_id bigint NOT NULL,
    file_id text NOT NULL,
    original_name text NOT NULL,
    content_type text NOT NULL,
    size_bytes bigint NOT NULL,
    sha256 text NOT NULL,
    vault_name text NOT NULL,
    wrapped_key text NOT NULL,
    CONSTRAINT hold_snapshot_file_size_ck CHECK ((size_bytes >= 0))
);


ALTER TABLE kasl_retained.hold_snapshot_file OWNER TO migrator;

--
-- Name: hold_snapshot_file_id_seq; Type: SEQUENCE; Schema: kasl_retained; Owner: migrator
--

ALTER TABLE kasl_retained.hold_snapshot_file ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_retained.hold_snapshot_file_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: hold_snapshot_id_seq; Type: SEQUENCE; Schema: kasl_retained; Owner: migrator
--

ALTER TABLE kasl_retained.hold_snapshot ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_retained.hold_snapshot_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: trade_record; Type: TABLE; Schema: kasl_retained; Owner: migrator
--

CREATE TABLE kasl_retained.trade_record (
    id bigint NOT NULL,
    source_key text NOT NULL,
    source_id bigint NOT NULL,
    kinds text NOT NULL,
    reference text NOT NULL,
    completed_at timestamp with time zone NOT NULL,
    expires_on date NOT NULL,
    separated_at timestamp with time zone NOT NULL,
    name text NOT NULL,
    email text,
    phone text,
    address text,
    fields jsonb NOT NULL,
    CONSTRAINT trade_record_fields_ck CHECK ((jsonb_typeof(fields) = 'array'::text)),
    CONSTRAINT trade_record_kinds_ck CHECK ((kinds ~ '^[A-Z_]+(,[A-Z_]+)*$'::text))
);


ALTER TABLE kasl_retained.trade_record OWNER TO migrator;

--
-- Name: trade_record_id_seq; Type: SEQUENCE; Schema: kasl_retained; Owner: migrator
--

ALTER TABLE kasl_retained.trade_record ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME kasl_retained.trade_record_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: example_ordered; Type: TABLE; Schema: site; Owner: migrator
--

CREATE TABLE site.example_ordered (
    id bigint NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    deleted_at timestamp with time zone,
    deleted_by bigint,
    name text NOT NULL,
    description text NOT NULL,
    sort_order integer NOT NULL
);


ALTER TABLE site.example_ordered OWNER TO migrator;

--
-- Name: example_ordered_id_seq; Type: SEQUENCE; Schema: site; Owner: migrator
--

ALTER TABLE site.example_ordered ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME site.example_ordered_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: example_page; Type: TABLE; Schema: site; Owner: migrator
--

CREATE TABLE site.example_page (
    id bigint NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    locale text NOT NULL,
    title text NOT NULL,
    body text NOT NULL,
    html_sanitizer_version integer NOT NULL
);


ALTER TABLE site.example_page OWNER TO migrator;

--
-- Name: example_page_id_seq; Type: SEQUENCE; Schema: site; Owner: migrator
--

ALTER TABLE site.example_page ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME site.example_page_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: example_post; Type: TABLE; Schema: site; Owner: migrator
--

CREATE TABLE site.example_post (
    id bigint NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    created_by bigint,
    updated_by bigint,
    version bigint NOT NULL,
    status text NOT NULL,
    published_at timestamp with time zone,
    scheduled_at timestamp with time zone,
    locale text NOT NULL,
    translation_group_id uuid,
    deleted_at timestamp with time zone,
    deleted_by bigint,
    title text NOT NULL,
    body text NOT NULL,
    html_sanitizer_version integer NOT NULL,
    starts_on date NOT NULL,
    ends_on date,
    venue text NOT NULL,
    CONSTRAINT example_post_dates_ck CHECK (((ends_on IS NULL) OR (ends_on >= starts_on))),
    CONSTRAINT example_post_status_ck CHECK ((status = ANY (ARRAY['DRAFT'::text, 'SCHEDULED'::text, 'PUBLISHED'::text, 'HIDDEN'::text])))
);


ALTER TABLE site.example_post OWNER TO migrator;

--
-- Name: example_post_id_seq; Type: SEQUENCE; Schema: site; Owner: migrator
--

ALTER TABLE site.example_post ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME site.example_post_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: member_post; Type: TABLE; Schema: site; Owner: migrator
--

CREATE TABLE site.member_post (
    id bigint NOT NULL,
    member_id bigint,
    author_name text,
    title text NOT NULL,
    body text NOT NULL,
    html_sanitizer_version integer NOT NULL,
    measure text,
    hidden boolean DEFAULT false NOT NULL,
    purge_pending boolean DEFAULT false NOT NULL,
    created_at timestamp with time zone NOT NULL,
    author_hidden boolean DEFAULT false NOT NULL,
    delete_requested_at timestamp with time zone,
    exposure_hidden boolean DEFAULT false NOT NULL,
    edited_at timestamp with time zone,
    version bigint DEFAULT 0 NOT NULL,
    CONSTRAINT member_post_measure_ck CHECK (((measure IS NULL) OR (measure = ANY (ARRAY['BLOCKED'::text, 'REMOVED'::text]))))
);


ALTER TABLE site.member_post OWNER TO migrator;

--
-- Name: member_post_id_seq; Type: SEQUENCE; Schema: site; Owner: migrator
--

ALTER TABLE site.member_post ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME site.member_post_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: sample_order; Type: TABLE; Schema: site; Owner: migrator
--

CREATE TABLE site.sample_order (
    id bigint NOT NULL,
    member_id bigint,
    order_number text NOT NULL,
    product text NOT NULL,
    amount bigint NOT NULL,
    buyer_name text,
    buyer_email text,
    buyer_phone text,
    buyer_address text,
    ordered_at timestamp with time zone NOT NULL,
    completed_at timestamp with time zone,
    withdrawn boolean DEFAULT false NOT NULL
);


ALTER TABLE site.sample_order OWNER TO migrator;

--
-- Name: sample_order_id_seq; Type: SEQUENCE; Schema: site; Owner: migrator
--

ALTER TABLE site.sample_order ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME site.sample_order_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);


--
-- Name: schema_history_example_ordered; Type: TABLE; Schema: site; Owner: migrator
--

CREATE TABLE site.schema_history_example_ordered (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


ALTER TABLE site.schema_history_example_ordered OWNER TO migrator;

--
-- Name: schema_history_example_page; Type: TABLE; Schema: site; Owner: migrator
--

CREATE TABLE site.schema_history_example_page (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


ALTER TABLE site.schema_history_example_page OWNER TO migrator;

--
-- Name: schema_history_example_post; Type: TABLE; Schema: site; Owner: migrator
--

CREATE TABLE site.schema_history_example_post (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


ALTER TABLE site.schema_history_example_post OWNER TO migrator;

--
-- Name: schema_history_member_post; Type: TABLE; Schema: site; Owner: migrator
--

CREATE TABLE site.schema_history_member_post (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


ALTER TABLE site.schema_history_member_post OWNER TO migrator;

--
-- Name: schema_history_sample_order; Type: TABLE; Schema: site; Owner: migrator
--

CREATE TABLE site.schema_history_sample_order (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


ALTER TABLE site.schema_history_sample_order OWNER TO migrator;

--
-- Data for Name: accessibility_mark; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.accessibility_mark (id, certifier, certified_on, expires_on, scope, updated_by, updated_by_name, updated_at, version) FROM stdin;
\.


--
-- Data for Name: admin_credential; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.admin_credential (id, admin_user_id, type, credential_id, public_key, aaguid, sign_count, uv_initialized, backup_eligible, backup_state, name, suspended_at, last_used_at, created_at, updated_at, created_by, updated_by, version) FROM stdin;
\.


--
-- Data for Name: admin_login_ip; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.admin_login_ip (admin_user_id, ip_key, first_seen_at, last_seen_at) FROM stdin;
\.


--
-- Data for Name: admin_menu_super_admin_only; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.admin_menu_super_admin_only (menu_key, marked_at) FROM stdin;
\.


--
-- Data for Name: admin_recovery_code; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.admin_recovery_code (id, admin_user_id, code_sealed, batch_id, used_at, created_at) FROM stdin;
\.


--
-- Data for Name: admin_role; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.admin_role (id, name, description, system, created_at, updated_at, created_by, updated_by, version) FROM stdin;
\.


--
-- Data for Name: admin_role_permission; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.admin_role_permission (id, admin_role_id, menu_key, action) FROM stdin;
\.


--
-- Data for Name: admin_token; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.admin_token (id, admin_user_id, kind, token_hash, expires_at, used_at, revoked_at, created_at, updated_at, created_by, updated_by, version, recovery_code_id) FROM stdin;
\.


--
-- Data for Name: admin_user; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.admin_user (id, webauthn_user_handle, username, display_name, email, email_verified_at, admin_role_id, status, failed_login_count, locked_until, expires_on, last_login_at, created_at, updated_at, created_by, updated_by, version, pending_email, link_mail_status) FROM stdin;
\.


--
-- Data for Name: ai_action_nonce; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.ai_action_nonce (nonce, expires_at) FROM stdin;
\.


--
-- Data for Name: ai_assist; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.ai_assist (owner_type, owner_id, kind, marked_at) FROM stdin;
\.


--
-- Data for Name: ai_assistant_stat; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.ai_assistant_stat (day, profile, event, hits) FROM stdin;
\.


--
-- Data for Name: ai_usage; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.ai_usage (id, started_at, finished_at, task, prompt_version, provider, model, actor_id, status, input_tokens, output_tokens, profile, continuation, failure) FROM stdin;
\.


--
-- Data for Name: app_start; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.app_start (id, started_at) FROM stdin;
t	2026-12-29 14:14:07.423477+00
\.


--
-- Data for Name: backup_exclusion; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.backup_exclusion (schema_name, table_name) FROM stdin;
kasl	spring_session
kasl	spring_session_attributes
kasl	rate_limit
kasl	member_session
\.


--
-- Data for Name: board; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.board (id, created_at, updated_at, created_by, updated_by, version, slug, description) FROM stdin;
1	2026-12-29 14:14:07.312144+00	2026-12-29 14:14:07.312144+00	\N	\N	0	notice	
2	2026-12-29 14:14:07.312144+00	2026-12-29 14:14:07.312144+00	\N	\N	0	press	
3	2026-12-29 14:14:07.312144+00	2026-12-29 14:14:07.312144+00	\N	\N	0	library	
\.


--
-- Data for Name: board_category; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.board_category (id, board_id, name, sort_order) FROM stdin;
\.


--
-- Data for Name: board_category_name; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.board_category_name (category_id, locale, name) FROM stdin;
\.


--
-- Data for Name: board_description; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.board_description (board_id, locale, description) FROM stdin;
\.


--
-- Data for Name: board_post; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.board_post (id, created_at, updated_at, created_by, updated_by, version, status, published_at, scheduled_at, locale, translation_group_id, deleted_at, deleted_by, board_id, category_id, title, body, html_sanitizer_version, pinned, body_text) FROM stdin;
1	2026-12-29 14:14:08.284091+00	2026-12-29 14:14:08.284091+00	\N	\N	0	PUBLISHED	2026-12-29 14:14:08.284091+00	\N	ko	\N	\N	\N	1	\N	업그레이드 기준 게시글	<p>기준선에 있던 게시글입니다.</p>	1	f	 기준선에 있던 게시글입니다. 
\.


--
-- Data for Name: comment; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.comment (id, thread_id, parent_id, depth, author_kind, nickname, password_hash, password_failed_count, password_locked_until, guest_email, ip_hash, body, status, report_blocked, report_removed, author_hidden, detached, flag_reasons, flag_word, created_at, edited_at, status_changed_at, version, body_version, delete_held_at, delete_held_by_author, reply_notice, hide_notified, noticed) FROM stdin;
\.


--
-- Data for Name: comment_banned_word; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.comment_banned_word (id, word, created_by, created_at) FROM stdin;
\.


--
-- Data for Name: comment_block; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.comment_block (id, ip_hash, until, reason, created_by, created_at) FROM stdin;
\.


--
-- Data for Name: comment_delete_token; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.comment_delete_token (id, comment_id, token_hash, expires_at, created_at) FROM stdin;
\.


--
-- Data for Name: comment_email_code; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.comment_email_code (id, binding_hash, address_key, code_hash, attempts, extensions, expires_at, created_at, verified_until) FROM stdin;
\.


--
-- Data for Name: comment_incident_recipient; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.comment_incident_recipient (id, notice_id, comment_id) FROM stdin;
\.


--
-- Data for Name: comment_member_author; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.comment_member_author (comment_id, member_id) FROM stdin;
\.


--
-- Data for Name: comment_member_setting; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.comment_member_setting (member_id, notice, updated_at) FROM stdin;
\.


--
-- Data for Name: comment_notice; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.comment_notice (id, kind, thread_id, parent_id, first_at, sent_at, skipped, recipient_key) FROM stdin;
\.


--
-- Data for Name: comment_notice_item; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.comment_notice_item (comment_id, notice_id) FROM stdin;
\.


--
-- Data for Name: comment_target_setting; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.comment_target_setting (owner_type, scope, audience, member_review, guest_review, updated_by, updated_at, version) FROM stdin;
\.


--
-- Data for Name: comment_thread; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.comment_thread (id, owner_type, owner_id, public_count, closed_at, closed_by, closed_mode, closed_reason, created_at, owner_purged_at, owner_path, author_notice) FROM stdin;
\.


--
-- Data for Name: content_purge_hold; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.content_purge_hold (owner_type, owner_id, held_at, cause) FROM stdin;
\.


--
-- Data for Name: content_tag; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.content_tag (owner_type, owner_id, locale, tag_key, name, "position") FROM stdin;
\.


--
-- Data for Name: exposure_allow_value; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.exposure_allow_value (id, value_sealed, display, description, created_by, created_at) FROM stdin;
\.


--
-- Data for Name: exposure_finding; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.exposure_finding (id, target_type, target_id, label, top_grade, listed, content_hash, status, origin, first_found_at, checked_at, handled_by, handled_by_name, handled_at, note, hidden_state, version, author_edited_at, recheck, overdue_recorded_at) FROM stdin;
\.


--
-- Data for Name: exposure_finding_item; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.exposure_finding_item (finding_id, field, kind, grade, item_count, listed) FROM stdin;
\.


--
-- Data for Name: exposure_scan_cursor; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.exposure_scan_cursor (target_type, last_id, rules_version, pass_started_at, last_pass_finished_at, failed_at) FROM stdin;
\.


--
-- Data for Name: file; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.file (id, public_id, kind, storage_key, original_name, content_type, size_bytes, sha256, width, height, default_alt, visibility, quarantined_at, quarantine_signature, uploaded_by, created_at, slot, quarantine_reason) FROM stdin;
\.


--
-- Data for Name: file_link; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.file_link (id, file_id, owner_type, owner_id, role, sort_order, focal_x, focal_y, alt_text, alt_state, long_description, owner_visibility, created_at) FROM stdin;
\.


--
-- Data for Name: file_og_job; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.file_og_job (id, file_id, variant_name, focal_x, focal_y, status, attempts, last_error, next_attempt_at, created_at) FROM stdin;
\.


--
-- Data for Name: file_owner; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.file_owner (owner_type, owner_id, visibility) FROM stdin;
\.


--
-- Data for Name: file_purge_job; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.file_purge_job (id, storage_key, delete_object, purge_cache, attempts, last_error, next_attempt_at, created_at) FROM stdin;
\.


--
-- Data for Name: file_upload_block_alert; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.file_upload_block_alert (id, occurred_at, detected_by, cause, signature, temp_name) FROM stdin;
\.


--
-- Data for Name: file_variant; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.file_variant (id, file_id, name, storage_key, width, height, size_bytes) FROM stdin;
\.


--
-- Data for Name: file_vault; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.file_vault (id, file_id, file_public_id, original_name, content_type, size_bytes, sha256, owner_type, owner_id, reason, vault_name, wrapped_key, vaulted_at, destroyed_at, destroy_result) FROM stdin;
\.


--
-- Data for Name: form_reply_token; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.form_reply_token (id, submission_id, token_hash, expires_at, created_at) FROM stdin;
\.


--
-- Data for Name: form_submission; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.form_submission (id, form_key, field_values, locale, status, consented_at, consent_text, policy_version, handled_by, handled_at, purge_at, created_at, version, member_id, reply_body, replied_by, replied_at, reply_updated_by, reply_updated_at, list_title_hidden, idempotency_key) FROM stdin;
\.


--
-- Data for Name: host_job_missing; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.host_job_missing (job, since) FROM stdin;
\.


--
-- Data for Name: image_slot_state; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.image_slot_state (name, definition, previous_definition, changed_at) FROM stdin;
hero	2560x4096;-;jpg;960,1440,1920,2560	\N	\N
content	1520x4096;4096;jpg;480,960,1440	\N	\N
gallery	2048x2048;-;jpg;480,960,1440,1920	\N	\N
portrait	640x4096;-;jpg;480	\N	\N
logo	800x800;-;png;480	\N	\N
\.


--
-- Data for Name: internal_plan_omission; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.internal_plan_omission (id, entity, under_ten_thousand, recorded_by, recorded_by_name, recorded_at) FROM stdin;
\.


--
-- Data for Name: internal_plan_read; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.internal_plan_read (admin_user_id, version, read_at) FROM stdin;
\.


--
-- Data for Name: ip_access_rule; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.ip_access_rule (id, kind, cidr, scope, expires_at, reason, created_by, created_at) FROM stdin;
\.


--
-- Data for Name: launch_step_deferral; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.launch_step_deferral (step, deferred_by, deferred_by_name, deferred_at) FROM stdin;
\.


--
-- Data for Name: legal_profile_applied; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.legal_profile_applied (id, organization_type, child_protection_facilities, sensitive_membership, telecom_business, applied_at, damage_guarantee, ciso, preventive_measure_operator, sales_kinds, sales_buyers, sales_recurring) FROM stdin;
1	commercial		no	no	2026-12-29 14:14:07.451362+00	below	designate	no	none	none	none
\.


--
-- Data for Name: legal_request; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.legal_request (id, intake_no, basis, measure, requester, received_on, due_on, document_no, detail, work, comply, comply_reason, notify_author, notify_reason, opinion, status, stage, stage_on, objection_from, objection_restart, resume_restored, resume_check_on, result_reported_on, created_by, created_by_name, created_at, closed_at, retention_hold_reason, retention_hold_review_on, version) FROM stdin;
\.


--
-- Data for Name: legal_request_contact; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.legal_request_contact (request_id, kind, sealed, created_at) FROM stdin;
\.


--
-- Data for Name: legal_request_event; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.legal_request_event (id, request_id, kind, occurred_on, channel, result, note, created_by, created_by_name, created_at) FROM stdin;
\.


--
-- Data for Name: legal_request_file; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.legal_request_file (id, request_id, vault_id, kind, created_by, created_by_name, created_at) FROM stdin;
\.


--
-- Data for Name: legal_request_target; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.legal_request_target (id, request_id, target_type, target_id, report_id, location, author_member_id) FROM stdin;
\.


--
-- Data for Name: mail_batch; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.mail_batch (id, total, sent, failed, opened_at, service_failures, paused_until) FROM stdin;
\.


--
-- Data for Name: mail_health; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.mail_health (id, consecutive_failures, last_success_at, last_failure_at) FROM stdin;
1	0	\N	\N
\.


--
-- Data for Name: mail_outbox; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.mail_outbox (id, kind, recipient, locale, subject, body, body_html, status, attempts, next_attempt_at, last_error, created_at, sent_at, recipient_key, attachment_vault_ids, batch_id) FROM stdin;
\.


--
-- Data for Name: maintenance_preview_link; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.maintenance_preview_link (id, round, token_hash, label, expires_at, created_at, first_used_at) FROM stdin;
\.


--
-- Data for Name: maintenance_preview_round; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.maintenance_preview_round (round, signing_key, created_at) FROM stdin;
\.


--
-- Data for Name: maintenance_schedule; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.maintenance_schedule (id, starts_at, ends_at, reasons, updated_by, updated_by_name, updated_at, version) FROM stdin;
\.


--
-- Data for Name: member; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member (id, email, nickname, nickname_key, locale, status, password_hash, failed_login_count, locked_until, two_step_locked_until, last_login_at, email_verified_at, status_changed_at, suspended_at, identity_check, two_step_enabled_at, policy_version, terms_version, terms_agreed_at, dormant_notice_at, created_at, updated_at, version) FROM stdin;
\.


--
-- Data for Name: member_consent; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_consent (id, member_id, item, version, agreed_at, withdrawn_at, guardian_provider, guardian_di_hmac, guardian_statement_version) FROM stdin;
\.


--
-- Data for Name: member_credential; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_credential (id, member_id, credential_id, public_key, aaguid, sign_count, uv_initialized, backup_eligible, backup_state, name, created_at, last_used_at) FROM stdin;
\.


--
-- Data for Name: member_email_code; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_email_code (id, purpose, binding_hash, member_id, email, locale, code_hash, attempts, expires_at, verified_at, verified_until, created_at, extensions, verified_extensions) FROM stdin;
\.


--
-- Data for Name: member_guardian; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_guardian (member_id, expires_at, requested_at, consented_at, provider, di_hmac, statement_version, basis, turned_14_at, notice_due) FROM stdin;
\.


--
-- Data for Name: member_identity; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_identity (member_id, provider, di_hmac, adult_verified_on, name, ci_encrypted, verified_at) FROM stdin;
\.


--
-- Data for Name: member_incident_recipient; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_incident_recipient (id, notice_id, member_id) FROM stdin;
\.


--
-- Data for Name: member_invite; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_invite (id, email, locale, token_hash, expires_at, invited_by, created_at) FROM stdin;
\.


--
-- Data for Name: member_job_state; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_job_state (id, job, failed_at, failure_count) FROM stdin;
\.


--
-- Data for Name: member_keep_login; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_keep_login (id, member_id, series_hash, token_hash, previous_token_hash, rotated_at, session_id, device_label, created_at, last_used_at, expires_at) FROM stdin;
\.


--
-- Data for Name: member_login_ip; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_login_ip (id, member_id, ip_hash, first_seen_at, last_seen_at) FROM stdin;
\.


--
-- Data for Name: member_passkey_handle; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_passkey_handle (member_id, user_handle, created_at) FROM stdin;
\.


--
-- Data for Name: member_reset_notice; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_reset_notice (member_id, created_at) FROM stdin;
\.


--
-- Data for Name: member_scheduled_suspension; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_scheduled_suspension (id, member_id, starts_at, ends_at, source, request_id, first_request_id, created_at, started_at, ended_at) FROM stdin;
\.


--
-- Data for Name: member_session; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_session (id, member_id, token_hash, created_at, last_activity_at, self_check_attempts) FROM stdin;
\.


--
-- Data for Name: member_social; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_social (id, member_id, provider, provider_user_id, linked_at) FROM stdin;
\.


--
-- Data for Name: member_terms_history; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_terms_history (member_id, version, agreed_at) FROM stdin;
\.


--
-- Data for Name: member_token; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_token (id, member_id, kind, token_hash, expires_at, used_at, created_at) FROM stdin;
\.


--
-- Data for Name: member_upload; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_upload (id, member_id, file_public_id, size_bytes, created_at) FROM stdin;
\.


--
-- Data for Name: member_usage_notice_refusal; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.member_usage_notice_refusal (member_id, refused_at, method, received_on) FROM stdin;
\.


--
-- Data for Name: policy_document; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.policy_document (id, kind, version, status, effective_from, effective_to, body_html, html_sanitizer_version, generated_from, major_change, reconsent_required, change_reason, approved_by_name, approved_by_title, approved_at, approval_ref, created_by, created_at, updated_by, updated_at, lock_version, privacy_checked_version) FROM stdin;
\.


--
-- Data for Name: popup_zone_item; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.popup_zone_item (id, created_at, updated_at, created_by, updated_by, version, deleted_at, deleted_by, title, body_text, link_url, new_window, placement, locale, starts_at, ends_at, sort_order) FROM stdin;
\.


--
-- Data for Name: privacy_incident; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.privacy_incident (id, title, kind, known_at, breach_confirmed_at, known_how, occurred_note, affected_groups, subject_estimate, sensitive_or_unique, external_intrusion, report_status, reported_at, report_note, intrusion_report_status, intrusion_reported_at, intrusion_report_note, mitigation, late_reason, status, closed_at, created_by, created_by_name, created_at, updated_by_name, updated_at, version) FROM stdin;
\.


--
-- Data for Name: privacy_incident_form_recipient; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.privacy_incident_form_recipient (id, notice_id, submission_id, email_field) FROM stdin;
\.


--
-- Data for Name: privacy_incident_notice; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.privacy_incident_notice (id, incident_id, kind, channel, audience, recipient_count, unknown_contact_count, first_noticed_count, first_breach_noticed_count, breach_wording, variant, contents, content_hash, answers, purpose, manual_method, posting_location, posting_from, posting_until, mail_batch_id, failed_mails_confirmed, sent_at, created_by, created_by_name) FROM stdin;
\.


--
-- Data for Name: privacy_incident_notice_draft; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.privacy_incident_notice_draft (incident_id, kind, purpose, incident_kind, answers, texts, languages, posting_built_from, basis_notice_id, version, created_at, updated_at, updated_by, updated_by_name) FROM stdin;
\.


--
-- Data for Name: privacy_provision; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.privacy_provision (id, hold_id, requested_on, requester, use_type, status, request_type, recipient_org, recipient_contact, purpose, legal_basis_note, items, provided_on, period_note, form, limitation_request, access_visibility, hidden_basis, choice_reason, closed_at, created_by, created_by_name, created_at, updated_by_name, updated_at, version, series_of, basis_article, basis_item, basis_judgement, recipient_revision, recipient_id) FROM stdin;
\.


--
-- Data for Name: privacy_provision_scope; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.privacy_provision_scope (id, provision_id, "position", method, subject_type, condition, condition_summary, as_of, description, source_location, count_at_record) FROM stdin;
\.


--
-- Data for Name: privacy_provision_subject; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.privacy_provision_subject (scope_id, subject_type, subject_id) FROM stdin;
\.


--
-- Data for Name: privacy_recipient; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.privacy_recipient (id, revision, name, contact, purpose, items, recipient_retention, basis_article, basis_item, legal_basis_note, basis_judgement, basis_reason, consent_source, consent_outside_note, refusal_disadvantage, subject_type, delivery, delivery_reason, overseas, access_visibility, hidden_basis, started_on, ended_on, end_reason, created_by_name, created_at, updated_by_name, updated_at, version) FROM stdin;
\.


--
-- Data for Name: privacy_recipient_revision; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.privacy_recipient_revision (recipient_id, revision, effective_at) FROM stdin;
\.


--
-- Data for Name: privacy_request; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.privacy_request (id, received_on, channel, kinds, requester_relation, request_detail, identity_check, subject_ref, requester_name, requester_contact, requester_key, hold_id, due_on, deferred_reason, deferred_notified_on, outcome, refusal_basis, refusal_note, objection_method, action_note, notified_on, notice_method, closed_at, created_by, created_by_name, created_at, updated_by_name, updated_at, version, representative_proof, representative_proof_note, unverified_reason, verification_requests) FROM stdin;
\.


--
-- Data for Name: privacy_request_content; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.privacy_request_content (id, request_id, content_type, content_id, result) FROM stdin;
\.


--
-- Data for Name: privacy_request_recipient_check; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.privacy_request_recipient_check (request_id, recipient_id, recipient_name, included, checked_at, checked_by_name) FROM stdin;
\.


--
-- Data for Name: privacy_request_subject; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.privacy_request_subject (request_id, subject_type, subject_id) FROM stdin;
\.


--
-- Data for Name: privacy_request_unlisted_check; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.privacy_request_unlisted_check (request_id, provision_id, recipient_org, included, checked_at, checked_by_name) FROM stdin;
\.


--
-- Data for Name: privacy_request_withdrawn; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.privacy_request_withdrawn (request_id, choice, reason, decided_at) FROM stdin;
\.


--
-- Data for Name: rate_limit; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.rate_limit (kind, client_key, window_start, count, expires_at) FROM stdin;
\.


--
-- Data for Name: redirect; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.redirect (id, old_path, new_path, prefix, source, note, created_by, created_at) FROM stdin;
1	/upgrade-old-path	/example-posts	f	admin	\N	\N	2026-12-29 14:14:08.290025+00
\.


--
-- Data for Name: replay_run; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.replay_run (id, since, completed_at) FROM stdin;
\.


--
-- Data for Name: report; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.report (id, target_type, target_id, reason, detail, reporter_member_id, reporter_ip_hash, status, auto_blocked, measure_until, handled_by, handled_by_name, handled_at, handle_note, created_at, version, illegal_kinds, location, agency_name, agency_channel, formal_at, formal_token_hash, formal_token_expires_at, measure_started_at, review_requested_on, review_replied_on, review_result, review_reason, auto_block_skipped, personal_channel, delete_requested_at, delete_request_cause, investigator_reported_on, investigator_agency, investigator_receipt, legal_request_id, illegal_marked_at, author_hide_notice, author_release_notice) FROM stdin;
\.


--
-- Data for Name: report_contact; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.report_contact (report_id, kind, sealed, locale, consent_version, consented_at, notice_due_on, notice_extended_until, notice_extension_reason, notice_extended_at, result_notified_at, retain_until, created_at) FROM stdin;
\.


--
-- Data for Name: retention_hold; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.retention_hold (id, target_type, target_id, period_from, period_to, reason, reference, expires_on, created_by, created_by_name, created_at, extended_at, released_at, released_by_name, updated_at, version, basis, reason_type, legal_basis, issued_on, secrecy, notice_answer, notice_permitted, notice_record, notice_sent_at, notice_sent_by_name, consent_items, log_from, log_to, log_ip, scope, access_handling, investigator_notice_plan, release_contact_requested, disclosure, consent_notice, choice_reason, agency_notified_on, agency_notice_note) FROM stdin;
\.


--
-- Data for Name: retention_hold_grace; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.retention_hold_grace (id, reopened_on) FROM stdin;
\.


--
-- Data for Name: retention_setting_applied; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.retention_setting_applied (name, value, applied_at) FROM stdin;
kasl.legal.records-retention-years	3	2026-12-29 14:14:07.43481+00
kasl.legal.records-retention-reason	처리한 내용에 대한 문의와 분쟁, 행정 조사에 답하기 위해	2026-12-29 14:14:07.43481+00
kasl.legal.review-records-retention-years	3	2026-12-29 14:14:07.43481+00
kasl.legal.review-records-retention-reason	1년 주기 점검이 늦어져도 지난 기록을 이어 보고, 감사 로그(3년)와 같은 기간 동안 이행을 보이기 위해	2026-12-29 14:14:07.43481+00
kasl.legal.review-records-retention-years.applied.account-review	3	2026-12-29 14:14:07.43481+00
kasl.legal.access-log-keep-days	93	2026-12-29 14:14:07.43481+00
kasl.legal.backup-retention-days	60	2026-12-29 14:14:07.43481+00
kasl.legal.records-retention-years.applied.illegal-filming-report	3	2026-12-29 14:14:07.43481+00
kasl.legal.request-documents-retention-months	6	2026-12-29 14:14:07.43481+00
kasl.legal.request-documents-retention-reason	요청에 따른 조치에 대한 이의와 분쟁에 답하기 위해	2026-12-29 14:14:07.43481+00
\.


--
-- Data for Name: scheduled_publish_failure; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.scheduled_publish_failure (owner_type, owner_id, failed_at, image_count) FROM stdin;
\.


--
-- Data for Name: schema_history; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.schema_history (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) FROM stdin;
1	1	core	SQL	V1__core.sql	170008692	migrator	2026-12-29 23:14:01.065205	156	t
\.


--
-- Data for Name: schema_history_ai; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.schema_history_ai (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) FROM stdin;
1	0	<< Flyway Baseline >>	BASELINE	<< Flyway Baseline >>	\N	migrator	2026-12-29 23:14:01.55439	0	t
2	1	ai	SQL	V1__ai.sql	1892485332	migrator	2026-12-29 23:14:01.563754	5	t
\.


--
-- Data for Name: schema_history_board; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.schema_history_board (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) FROM stdin;
1	0	<< Flyway Baseline >>	BASELINE	<< Flyway Baseline >>	\N	migrator	2026-12-29 23:14:01.457529	0	t
2	1	board	SQL	V1__board.sql	2026416939	migrator	2026-12-29 23:14:01.466937	6	t
3	2	board post text	SQL	V2__board_post_text.sql	209973482	migrator	2026-12-29 23:14:01.480984	1	t
4	3	board post text fill	SQL	V3__board_post_text_fill.sql	247084617	migrator	2026-12-29 23:14:01.492564	3	t
5	4	board post locale index	SQL	V4__board_post_locale_index.sql	306847325	migrator	2026-12-29 23:14:01.517452	13	t
\.


--
-- Data for Name: schema_history_comment; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.schema_history_comment (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) FROM stdin;
1	0	<< Flyway Baseline >>	BASELINE	<< Flyway Baseline >>	\N	migrator	2026-12-29 23:14:01.607413	0	t
2	1	comment	SQL	V1__comment.sql	-568112690	migrator	2026-12-29 23:14:01.618701	16	t
\.


--
-- Data for Name: schema_history_comment_member; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.schema_history_comment_member (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) FROM stdin;
1	0	<< Flyway Baseline >>	BASELINE	<< Flyway Baseline >>	\N	migrator	2026-12-29 23:14:01.67293	0	t
2	1	comment member	SQL	V1__comment_member.sql	1597005995	migrator	2026-12-29 23:14:01.682094	2	t
\.


--
-- Data for Name: schema_history_member; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.schema_history_member (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) FROM stdin;
1	0	<< Flyway Baseline >>	BASELINE	<< Flyway Baseline >>	\N	migrator	2026-12-29 23:14:01.37753	0	t
2	1	member	SQL	V1__member.sql	918165978	migrator	2026-12-29 23:14:01.389687	28	t
\.


--
-- Data for Name: schema_history_moderation; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.schema_history_moderation (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) FROM stdin;
1	0	<< Flyway Baseline >>	BASELINE	<< Flyway Baseline >>	\N	migrator	2026-12-29 23:14:01.308861	0	t
2	1	moderation	SQL	V1__moderation.sql	232175061	migrator	2026-12-29 23:14:01.320214	15	t
\.


--
-- Data for Name: setting; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.setting (key, locale, value, updated_by, updated_at, version) FROM stdin;
\.


--
-- Data for Name: shedlock; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.shedlock (name, lock_until, locked_at, locked_by) FROM stdin;
kasl.review.holiday-sync	2026-12-29 14:14:27.473621	2026-12-29 14:14:07.473621	web-dev
\.


--
-- Data for Name: site_holiday; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.site_holiday (id, holiday_on, kind, source, rule_key, name, created_at, created_by_id, created_by_name) FROM stdin;
1	2027-01-01	PUBLIC	KASL	new-year	\N	2026-12-29 14:14:07.481135+00	\N	\N
2	2027-02-06	PUBLIC	KASL	seollal	\N	2026-12-29 14:14:07.481135+00	\N	\N
3	2027-02-07	PUBLIC	KASL	seollal	\N	2026-12-29 14:14:07.481135+00	\N	\N
4	2027-02-08	PUBLIC	KASL	seollal	\N	2026-12-29 14:14:07.481135+00	\N	\N
5	2027-02-09	SUBSTITUTE	KASL	seollal	\N	2026-12-29 14:14:07.481135+00	\N	\N
6	2027-03-01	PUBLIC	KASL	independence	\N	2026-12-29 14:14:07.481135+00	\N	\N
7	2027-05-01	PUBLIC	KASL	labor	\N	2026-12-29 14:14:07.481135+00	\N	\N
8	2027-05-03	SUBSTITUTE	KASL	labor	\N	2026-12-29 14:14:07.481135+00	\N	\N
9	2027-05-05	PUBLIC	KASL	children	\N	2026-12-29 14:14:07.481135+00	\N	\N
10	2027-05-13	PUBLIC	KASL	buddha	\N	2026-12-29 14:14:07.481135+00	\N	\N
11	2027-06-06	PUBLIC	KASL	memorial	\N	2026-12-29 14:14:07.481135+00	\N	\N
12	2027-07-17	PUBLIC	KASL	constitution	\N	2026-12-29 14:14:07.481135+00	\N	\N
13	2027-07-19	SUBSTITUTE	KASL	constitution	\N	2026-12-29 14:14:07.481135+00	\N	\N
14	2027-08-15	PUBLIC	KASL	liberation	\N	2026-12-29 14:14:07.481135+00	\N	\N
15	2027-08-16	SUBSTITUTE	KASL	liberation	\N	2026-12-29 14:14:07.481135+00	\N	\N
16	2027-09-14	PUBLIC	KASL	chuseok	\N	2026-12-29 14:14:07.481135+00	\N	\N
17	2027-09-15	PUBLIC	KASL	chuseok	\N	2026-12-29 14:14:07.481135+00	\N	\N
18	2027-09-16	PUBLIC	KASL	chuseok	\N	2026-12-29 14:14:07.481135+00	\N	\N
19	2027-10-03	PUBLIC	KASL	foundation	\N	2026-12-29 14:14:07.481135+00	\N	\N
20	2027-10-04	SUBSTITUTE	KASL	foundation	\N	2026-12-29 14:14:07.481135+00	\N	\N
21	2027-10-09	PUBLIC	KASL	hangul	\N	2026-12-29 14:14:07.481135+00	\N	\N
22	2027-10-11	SUBSTITUTE	KASL	hangul	\N	2026-12-29 14:14:07.481135+00	\N	\N
23	2027-12-25	PUBLIC	KASL	christmas	\N	2026-12-29 14:14:07.481135+00	\N	\N
24	2027-12-27	SUBSTITUTE	KASL	christmas	\N	2026-12-29 14:14:07.481135+00	\N	\N
\.


--
-- Data for Name: site_holiday_check; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.site_holiday_check (holiday_year, checked_at, checked_by_id, checked_by_name) FROM stdin;
\.


--
-- Data for Name: spring_session; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.spring_session (primary_id, session_id, creation_time, last_access_time, max_inactive_interval, expiry_time, principal_name) FROM stdin;
\.


--
-- Data for Name: spring_session_attributes; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.spring_session_attributes (session_primary_id, attribute_name, attribute_bytes) FROM stdin;
\.


--
-- Data for Name: trash_retention_restart; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.trash_retention_restart (id, restarted_at) FROM stdin;
\.


--
-- Data for Name: view_count; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.view_count (owner_type, owner_id, count) FROM stdin;
\.


--
-- Data for Name: work_hours; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.work_hours (id, effective_from, enabled, holidays_off, reason, source, created_at, created_by_id, created_by_name) FROM stdin;
1	1970-01-01 00:00:00+00	t	t	\N	CONFIG	2026-12-29 14:14:07.457709+00	\N	\N
\.


--
-- Data for Name: work_hours_day; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.work_hours_day (work_hours_id, day_of_week, start_minute, end_minute) FROM stdin;
1	1	540	1080
1	2	540	1080
1	3	540	1080
1	4	540	1080
1	5	540	1080
\.


--
-- Data for Name: work_hours_exemption; Type: TABLE DATA; Schema: kasl; Owner: migrator
--

COPY kasl.work_hours_exemption (id, admin_user_id, admin_name, reason, started_at, started_by_id, started_by_name, ended_at, ended_by_id, ended_by_name) FROM stdin;
\.


--
-- Data for Name: access_review; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.access_review (id, recorded_at, reviewed_at, reviewer_id, reviewer_name, reviewer_role, period_from, period_to, opinion, server_access_checked, anomalies, actions) FROM stdin;
\.


--
-- Data for Name: account_review; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.account_review (id, recorded_at, reviewed_at, reviewer_id, reviewer_name, reviewer_role, opinion, kept_count, changed_count, suspended_count) FROM stdin;
\.


--
-- Data for Name: account_review_item; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.account_review_item (id, recorded_at, account_review_id, admin_user_id, username, display_name, role_name, decision, new_role_name, reason) FROM stdin;
\.


--
-- Data for Name: audit_check; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.audit_check (id, recorded_at, audit_log_id, kind, verdict, note, follow_ups, follow_up_other, request_id, subject_admin_id, subject_admin_name, recorded_by_id, recorded_by_name, recorded_by_role) FROM stdin;
\.


--
-- Data for Name: audit_log; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.audit_log (id, occurred_at, actor_type, actor_id, actor_name, channel, action, target_type, target_id, target_label, subject_ref, detail, ip, user_agent) FROM stdin;
1	2026-12-29 14:14:07.434378+00	SYSTEM	\N	retention-settings	SYSTEM	legal.retention.initial	legal-profile	\N	\N	\N	{"after": "3", "setting": "kasl.legal.records-retention-years"}	\N	\N
2	2026-12-29 14:14:07.434378+00	SYSTEM	\N	retention-settings	SYSTEM	legal.retention.initial	legal-profile	\N	\N	\N	{"after": "처리한 내용에 대한 문의와 분쟁, 행정 조사에 답하기 위해", "setting": "kasl.legal.records-retention-reason"}	\N	\N
3	2026-12-29 14:14:07.434378+00	SYSTEM	\N	retention-settings	SYSTEM	legal.retention.initial	legal-profile	\N	\N	\N	{"after": "3", "setting": "kasl.legal.review-records-retention-years"}	\N	\N
4	2026-12-29 14:14:07.434378+00	SYSTEM	\N	retention-settings	SYSTEM	legal.retention.initial	legal-profile	\N	\N	\N	{"after": "1년 주기 점검이 늦어져도 지난 기록을 이어 보고, 감사 로그(3년)와 같은 기간 동안 이행을 보이기 위해", "setting": "kasl.legal.review-records-retention-reason"}	\N	\N
5	2026-12-29 14:14:07.434378+00	SYSTEM	\N	retention-settings	SYSTEM	legal.retention.initial	legal-profile	\N	\N	\N	{"after": "3", "setting": "kasl.legal.review-records-retention-years.applied.account-review"}	\N	\N
6	2026-12-29 14:14:07.434378+00	SYSTEM	\N	retention-settings	SYSTEM	legal.retention.initial	legal-profile	\N	\N	\N	{"after": "93", "setting": "kasl.legal.access-log-keep-days"}	\N	\N
7	2026-12-29 14:14:07.434378+00	SYSTEM	\N	retention-settings	SYSTEM	legal.retention.initial	legal-profile	\N	\N	\N	{"after": "60", "setting": "kasl.legal.backup-retention-days"}	\N	\N
8	2026-12-29 14:14:07.434378+00	SYSTEM	\N	retention-settings	SYSTEM	legal.retention.initial	legal-profile	\N	\N	\N	{"after": "3", "setting": "kasl.legal.records-retention-years.applied.illegal-filming-report"}	\N	\N
9	2026-12-29 14:14:07.434378+00	SYSTEM	\N	retention-settings	SYSTEM	legal.retention.initial	legal-profile	\N	\N	\N	{"after": "6", "setting": "kasl.legal.request-documents-retention-months"}	\N	\N
10	2026-12-29 14:14:07.434378+00	SYSTEM	\N	retention-settings	SYSTEM	legal.retention.initial	legal-profile	\N	\N	\N	{"after": "요청에 따른 조치에 대한 이의와 분쟁에 답하기 위해", "setting": "kasl.legal.request-documents-retention-reason"}	\N	\N
11	2026-12-29 14:14:07.457709+00	SYSTEM	\N	work-hours-config	SYSTEM	review.work-hours.change	work-hours	1	\N	\N	{"days": {"FRIDAY": "09:00-18:00", "MONDAY": "09:00-18:00", "TUESDAY": "09:00-18:00", "THURSDAY": "09:00-18:00", "WEDNESDAY": "09:00-18:00"}, "reason": null, "source": "CONFIG", "enabled": true, "holidaysOff": true, "effectiveFrom": "1970-01-01T00:00:00Z"}	\N	\N
12	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	1	\N	\N	{"date": "2027-01-01", "name": "1월 1일", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
13	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	2	\N	\N	{"date": "2027-02-06", "name": "설날 연휴", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
14	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	3	\N	\N	{"date": "2027-02-07", "name": "설날 연휴", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
15	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	4	\N	\N	{"date": "2027-02-08", "name": "설날 연휴", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
16	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	5	\N	\N	{"date": "2027-02-09", "name": "대체공휴일(설날 연휴)", "holidayKind": "SUBSTITUTE", "holidaySource": "KASL"}	\N	\N
17	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	6	\N	\N	{"date": "2027-03-01", "name": "삼일절", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
18	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	7	\N	\N	{"date": "2027-05-01", "name": "노동절", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
19	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	8	\N	\N	{"date": "2027-05-03", "name": "대체공휴일(노동절)", "holidayKind": "SUBSTITUTE", "holidaySource": "KASL"}	\N	\N
20	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	9	\N	\N	{"date": "2027-05-05", "name": "어린이날", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
21	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	10	\N	\N	{"date": "2027-05-13", "name": "부처님오신날", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
22	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	11	\N	\N	{"date": "2027-06-06", "name": "현충일", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
23	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	12	\N	\N	{"date": "2027-07-17", "name": "제헌절", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
24	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	13	\N	\N	{"date": "2027-07-19", "name": "대체공휴일(제헌절)", "holidayKind": "SUBSTITUTE", "holidaySource": "KASL"}	\N	\N
25	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	14	\N	\N	{"date": "2027-08-15", "name": "광복절", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
26	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	15	\N	\N	{"date": "2027-08-16", "name": "대체공휴일(광복절)", "holidayKind": "SUBSTITUTE", "holidaySource": "KASL"}	\N	\N
27	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	16	\N	\N	{"date": "2027-09-14", "name": "추석 연휴", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
28	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	17	\N	\N	{"date": "2027-09-15", "name": "추석 연휴", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
29	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	18	\N	\N	{"date": "2027-09-16", "name": "추석 연휴", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
30	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	19	\N	\N	{"date": "2027-10-03", "name": "개천절", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
31	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	20	\N	\N	{"date": "2027-10-04", "name": "대체공휴일(개천절)", "holidayKind": "SUBSTITUTE", "holidaySource": "KASL"}	\N	\N
32	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	21	\N	\N	{"date": "2027-10-09", "name": "한글날", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
33	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	22	\N	\N	{"date": "2027-10-11", "name": "대체공휴일(한글날)", "holidayKind": "SUBSTITUTE", "holidaySource": "KASL"}	\N	\N
34	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	23	\N	\N	{"date": "2027-12-25", "name": "기독탄신일", "holidayKind": "PUBLIC", "holidaySource": "KASL"}	\N	\N
35	2026-12-29 14:14:07.481135+00	SYSTEM	\N	holiday-rules	SYSTEM	review.holiday.add	site-holiday	24	\N	\N	{"date": "2027-12-27", "name": "대체공휴일(기독탄신일)", "holidayKind": "SUBSTITUTE", "holidaySource": "KASL"}	\N	\N
\.


--
-- Data for Name: audit_seal; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.audit_seal (seq, from_id, to_id, row_count, hash, format_version, sealed_at, purged_at) FROM stdin;
\.


--
-- Data for Name: dormant_account_keep; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.dormant_account_keep (id, recorded_at, decided_at, admin_user_id, username, display_name, role_name, reason, next_notice_at, decided_by_id, decided_by_name, decided_by_role) FROM stdin;
\.


--
-- Data for Name: malware_scan_log; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.malware_scan_log (id, recorded_at, kind, started_at, finished_at, result, signature_version, scanned_files, detections) FROM stdin;
\.


--
-- Data for Name: plan_review; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.plan_review (id, recorded_at, reviewed_at, reviewer_id, reviewer_name, reviewer_role, reviewed_on, plan_version, summary, checklist_revision) FROM stdin;
\.


--
-- Data for Name: plan_review_action; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.plan_review_action (id, recorded_at, plan_review_item_id, kind, done_on, done_by, note, evidence, new_due_on, recorded_by_id, recorded_by_name, recorded_by_role) FROM stdin;
\.


--
-- Data for Name: plan_review_item; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.plan_review_item (id, recorded_at, plan_review_id, item_key, item_no, item_title, basis, status, memo, action, action_due_on, group_key, check_key, check_text) FROM stdin;
\.


--
-- Data for Name: privacy_training; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.privacy_training (id, recorded_at, trained_on, other_audience, summary, recorded_by_id, recorded_by_name, recorded_by_role) FROM stdin;
\.


--
-- Data for Name: privacy_training_attendee; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.privacy_training_attendee (id, privacy_training_id, admin_user_id, display_name) FROM stdin;
\.


--
-- Data for Name: scale_duty_check; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.scale_duty_check (id, recorded_at, duty, status, checked_on, recorded_by_id, recorded_by_name, recorded_by_role) FROM stdin;
\.


--
-- Data for Name: usage_notice; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.usage_notice (id, recorded_at, noticed_on, method, channel, recipient_count, summary, recorded_by_id, recorded_by_name, recorded_by_role, mail_batch_id) FROM stdin;
\.


--
-- Data for Name: usage_notice_target; Type: TABLE DATA; Schema: kasl_audit; Owner: migrator
--

COPY kasl_audit.usage_notice_target (id, recorded_at, for_year, target, counted_total, recorded_by_id, recorded_by_name, recorded_by_role) FROM stdin;
\.


--
-- Data for Name: hold_snapshot; Type: TABLE DATA; Schema: kasl_retained; Owner: migrator
--

COPY kasl_retained.hold_snapshot (id, hold_id, target_type, target_id, via, member_id, written_at, fields, restricted, captured_at, text_key_name, text_wrapped_key) FROM stdin;
\.


--
-- Data for Name: hold_snapshot_file; Type: TABLE DATA; Schema: kasl_retained; Owner: migrator
--

COPY kasl_retained.hold_snapshot_file (id, snapshot_id, file_id, original_name, content_type, size_bytes, sha256, vault_name, wrapped_key) FROM stdin;
\.


--
-- Data for Name: trade_record; Type: TABLE DATA; Schema: kasl_retained; Owner: migrator
--

COPY kasl_retained.trade_record (id, source_key, source_id, kinds, reference, completed_at, expires_on, separated_at, name, email, phone, address, fields) FROM stdin;
\.


--
-- Data for Name: example_ordered; Type: TABLE DATA; Schema: site; Owner: migrator
--

COPY site.example_ordered (id, created_at, updated_at, created_by, updated_by, version, deleted_at, deleted_by, name, description, sort_order) FROM stdin;
\.


--
-- Data for Name: example_page; Type: TABLE DATA; Schema: site; Owner: migrator
--

COPY site.example_page (id, created_at, updated_at, created_by, updated_by, version, locale, title, body, html_sanitizer_version) FROM stdin;
\.


--
-- Data for Name: example_post; Type: TABLE DATA; Schema: site; Owner: migrator
--

COPY site.example_post (id, created_at, updated_at, created_by, updated_by, version, status, published_at, scheduled_at, locale, translation_group_id, deleted_at, deleted_by, title, body, html_sanitizer_version, starts_on, ends_on, venue) FROM stdin;
1	2026-12-29 14:14:08.278899+00	2026-12-29 14:14:08.278899+00	\N	\N	0	PUBLISHED	2026-12-29 14:14:08.278899+00	\N	ko	\N	\N	\N	업그레이드 기준 글	<p>기준선에 있던 본문입니다.</p>	1	2026-04-08	\N	대강당
\.


--
-- Data for Name: member_post; Type: TABLE DATA; Schema: site; Owner: migrator
--

COPY site.member_post (id, member_id, author_name, title, body, html_sanitizer_version, measure, hidden, purge_pending, created_at, author_hidden, delete_requested_at, exposure_hidden, edited_at, version) FROM stdin;
\.


--
-- Data for Name: sample_order; Type: TABLE DATA; Schema: site; Owner: migrator
--

COPY site.sample_order (id, member_id, order_number, product, amount, buyer_name, buyer_email, buyer_phone, buyer_address, ordered_at, completed_at, withdrawn) FROM stdin;
\.


--
-- Data for Name: schema_history_example_ordered; Type: TABLE DATA; Schema: site; Owner: migrator
--

COPY site.schema_history_example_ordered (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) FROM stdin;
1	0	<< Flyway Baseline >>	BASELINE	<< Flyway Baseline >>	\N	migrator	2026-12-29 23:14:01.763607	0	t
2	1	example ordered	SQL	V1__example_ordered.sql	-1246207824	migrator	2026-12-29 23:14:01.771717	1	t
\.


--
-- Data for Name: schema_history_example_page; Type: TABLE DATA; Schema: site; Owner: migrator
--

COPY site.schema_history_example_page (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) FROM stdin;
1	0	<< Flyway Baseline >>	BASELINE	<< Flyway Baseline >>	\N	migrator	2026-12-29 23:14:01.809014	0	t
2	1	example page	SQL	V1__example_page.sql	-848829913	migrator	2026-12-29 23:14:01.818371	1	t
\.


--
-- Data for Name: schema_history_example_post; Type: TABLE DATA; Schema: site; Owner: migrator
--

COPY site.schema_history_example_post (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) FROM stdin;
1	1	example post	SQL	V1__example_post.sql	-898757598	migrator	2026-12-29 23:14:01.726716	2	t
\.


--
-- Data for Name: schema_history_member_post; Type: TABLE DATA; Schema: site; Owner: migrator
--

COPY site.schema_history_member_post (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) FROM stdin;
1	0	<< Flyway Baseline >>	BASELINE	<< Flyway Baseline >>	\N	migrator	2026-12-29 23:14:01.855598	0	t
2	1	member post	SQL	V1__member_post.sql	-1455341323	migrator	2026-12-29 23:14:01.864398	2	t
\.


--
-- Data for Name: schema_history_sample_order; Type: TABLE DATA; Schema: site; Owner: migrator
--

COPY site.schema_history_sample_order (installed_rank, version, description, type, script, checksum, installed_by, installed_on, execution_time, success) FROM stdin;
1	0	<< Flyway Baseline >>	BASELINE	<< Flyway Baseline >>	\N	migrator	2026-12-29 23:14:01.900627	0	t
2	1	sample order	SQL	V1__sample_order.sql	1382824167	migrator	2026-12-29 23:14:01.909136	2	t
\.


--
-- Name: accessibility_mark_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.accessibility_mark_id_seq', 1, false);


--
-- Name: admin_credential_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.admin_credential_id_seq', 1, false);


--
-- Name: admin_recovery_code_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.admin_recovery_code_id_seq', 1, false);


--
-- Name: admin_role_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.admin_role_id_seq', 1, false);


--
-- Name: admin_role_permission_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.admin_role_permission_id_seq', 1, false);


--
-- Name: admin_token_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.admin_token_id_seq', 1, false);


--
-- Name: admin_user_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.admin_user_id_seq', 1, false);


--
-- Name: ai_usage_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.ai_usage_id_seq', 1, false);


--
-- Name: board_category_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.board_category_id_seq', 1, false);


--
-- Name: board_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.board_id_seq', 3, true);


--
-- Name: board_post_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.board_post_id_seq', 1, true);


--
-- Name: comment_banned_word_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.comment_banned_word_id_seq', 1, false);


--
-- Name: comment_block_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.comment_block_id_seq', 1, false);


--
-- Name: comment_delete_token_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.comment_delete_token_id_seq', 1, false);


--
-- Name: comment_email_code_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.comment_email_code_id_seq', 1, false);


--
-- Name: comment_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.comment_id_seq', 1, false);


--
-- Name: comment_incident_recipient_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.comment_incident_recipient_id_seq', 1, false);


--
-- Name: comment_notice_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.comment_notice_id_seq', 1, false);


--
-- Name: comment_thread_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.comment_thread_id_seq', 1, false);


--
-- Name: exposure_allow_value_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.exposure_allow_value_id_seq', 1, false);


--
-- Name: exposure_finding_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.exposure_finding_id_seq', 1, false);


--
-- Name: file_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.file_id_seq', 1, false);


--
-- Name: file_link_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.file_link_id_seq', 1, false);


--
-- Name: file_og_job_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.file_og_job_id_seq', 1, false);


--
-- Name: file_purge_job_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.file_purge_job_id_seq', 1, false);


--
-- Name: file_upload_block_alert_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.file_upload_block_alert_id_seq', 1, false);


--
-- Name: file_variant_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.file_variant_id_seq', 1, false);


--
-- Name: file_vault_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.file_vault_id_seq', 1, false);


--
-- Name: form_reply_token_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.form_reply_token_id_seq', 1, false);


--
-- Name: form_submission_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.form_submission_id_seq', 1, false);


--
-- Name: ip_access_rule_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.ip_access_rule_id_seq', 1, false);


--
-- Name: legal_profile_applied_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.legal_profile_applied_id_seq', 1, true);


--
-- Name: legal_request_event_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.legal_request_event_id_seq', 1, false);


--
-- Name: legal_request_file_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.legal_request_file_id_seq', 1, false);


--
-- Name: legal_request_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.legal_request_id_seq', 1, false);


--
-- Name: legal_request_intake_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.legal_request_intake_seq', 1, false);


--
-- Name: legal_request_target_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.legal_request_target_id_seq', 1, false);


--
-- Name: mail_batch_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.mail_batch_id_seq', 1, false);


--
-- Name: mail_outbox_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.mail_outbox_id_seq', 1, false);


--
-- Name: maintenance_preview_link_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.maintenance_preview_link_id_seq', 1, false);


--
-- Name: maintenance_schedule_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.maintenance_schedule_id_seq', 1, false);


--
-- Name: member_consent_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.member_consent_id_seq', 1, false);


--
-- Name: member_credential_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.member_credential_id_seq', 1, false);


--
-- Name: member_email_code_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.member_email_code_id_seq', 1, false);


--
-- Name: member_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.member_id_seq', 1, false);


--
-- Name: member_incident_recipient_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.member_incident_recipient_id_seq', 1, false);


--
-- Name: member_invite_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.member_invite_id_seq', 1, false);


--
-- Name: member_job_state_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.member_job_state_id_seq', 1, false);


--
-- Name: member_keep_login_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.member_keep_login_id_seq', 1, false);


--
-- Name: member_login_ip_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.member_login_ip_id_seq', 1, false);


--
-- Name: member_scheduled_suspension_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.member_scheduled_suspension_id_seq', 1, false);


--
-- Name: member_session_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.member_session_id_seq', 1, false);


--
-- Name: member_social_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.member_social_id_seq', 1, false);


--
-- Name: member_token_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.member_token_id_seq', 1, false);


--
-- Name: member_upload_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.member_upload_id_seq', 1, false);


--
-- Name: policy_document_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.policy_document_id_seq', 1, false);


--
-- Name: popup_zone_item_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.popup_zone_item_id_seq', 1, false);


--
-- Name: privacy_incident_form_recipient_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.privacy_incident_form_recipient_id_seq', 1, false);


--
-- Name: privacy_incident_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.privacy_incident_id_seq', 1, false);


--
-- Name: privacy_incident_notice_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.privacy_incident_notice_id_seq', 1, false);


--
-- Name: privacy_provision_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.privacy_provision_id_seq', 1, false);


--
-- Name: privacy_provision_scope_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.privacy_provision_scope_id_seq', 1, false);


--
-- Name: privacy_recipient_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.privacy_recipient_id_seq', 1, false);


--
-- Name: privacy_request_content_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.privacy_request_content_id_seq', 1, false);


--
-- Name: privacy_request_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.privacy_request_id_seq', 1, false);


--
-- Name: redirect_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.redirect_id_seq', 1, true);


--
-- Name: replay_run_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.replay_run_id_seq', 1, false);


--
-- Name: report_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.report_id_seq', 1, false);


--
-- Name: retention_hold_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.retention_hold_id_seq', 1, false);


--
-- Name: site_holiday_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.site_holiday_id_seq', 24, true);


--
-- Name: work_hours_exemption_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.work_hours_exemption_id_seq', 1, false);


--
-- Name: work_hours_id_seq; Type: SEQUENCE SET; Schema: kasl; Owner: migrator
--

SELECT pg_catalog.setval('kasl.work_hours_id_seq', 1, true);


--
-- Name: access_review_id_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.access_review_id_seq', 1, false);


--
-- Name: account_review_id_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.account_review_id_seq', 1, false);


--
-- Name: account_review_item_id_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.account_review_item_id_seq', 1, false);


--
-- Name: audit_check_id_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.audit_check_id_seq', 1, false);


--
-- Name: audit_log_id_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.audit_log_id_seq', 35, true);


--
-- Name: audit_seal_seq_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.audit_seal_seq_seq', 1, false);


--
-- Name: dormant_account_keep_id_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.dormant_account_keep_id_seq', 1, false);


--
-- Name: malware_scan_log_id_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.malware_scan_log_id_seq', 1, false);


--
-- Name: plan_review_action_id_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.plan_review_action_id_seq', 1, false);


--
-- Name: plan_review_id_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.plan_review_id_seq', 1, false);


--
-- Name: plan_review_item_id_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.plan_review_item_id_seq', 1, false);


--
-- Name: privacy_training_attendee_id_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.privacy_training_attendee_id_seq', 1, false);


--
-- Name: privacy_training_id_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.privacy_training_id_seq', 1, false);


--
-- Name: scale_duty_check_id_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.scale_duty_check_id_seq', 1, false);


--
-- Name: usage_notice_id_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.usage_notice_id_seq', 1, false);


--
-- Name: usage_notice_target_id_seq; Type: SEQUENCE SET; Schema: kasl_audit; Owner: migrator
--

SELECT pg_catalog.setval('kasl_audit.usage_notice_target_id_seq', 1, false);


--
-- Name: hold_snapshot_file_id_seq; Type: SEQUENCE SET; Schema: kasl_retained; Owner: migrator
--

SELECT pg_catalog.setval('kasl_retained.hold_snapshot_file_id_seq', 1, false);


--
-- Name: hold_snapshot_id_seq; Type: SEQUENCE SET; Schema: kasl_retained; Owner: migrator
--

SELECT pg_catalog.setval('kasl_retained.hold_snapshot_id_seq', 1, false);


--
-- Name: trade_record_id_seq; Type: SEQUENCE SET; Schema: kasl_retained; Owner: migrator
--

SELECT pg_catalog.setval('kasl_retained.trade_record_id_seq', 1, false);


--
-- Name: example_ordered_id_seq; Type: SEQUENCE SET; Schema: site; Owner: migrator
--

SELECT pg_catalog.setval('site.example_ordered_id_seq', 1, false);


--
-- Name: example_page_id_seq; Type: SEQUENCE SET; Schema: site; Owner: migrator
--

SELECT pg_catalog.setval('site.example_page_id_seq', 1, false);


--
-- Name: example_post_id_seq; Type: SEQUENCE SET; Schema: site; Owner: migrator
--

SELECT pg_catalog.setval('site.example_post_id_seq', 1, true);


--
-- Name: member_post_id_seq; Type: SEQUENCE SET; Schema: site; Owner: migrator
--

SELECT pg_catalog.setval('site.member_post_id_seq', 1, false);


--
-- Name: sample_order_id_seq; Type: SEQUENCE SET; Schema: site; Owner: migrator
--

SELECT pg_catalog.setval('site.sample_order_id_seq', 1, false);


--
-- Name: accessibility_mark accessibility_mark_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.accessibility_mark
    ADD CONSTRAINT accessibility_mark_pkey PRIMARY KEY (id);


--
-- Name: admin_credential admin_credential_credential_id_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_credential
    ADD CONSTRAINT admin_credential_credential_id_ux UNIQUE (credential_id);


--
-- Name: admin_credential admin_credential_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_credential
    ADD CONSTRAINT admin_credential_pkey PRIMARY KEY (id);


--
-- Name: admin_login_ip admin_login_ip_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_login_ip
    ADD CONSTRAINT admin_login_ip_pk PRIMARY KEY (admin_user_id, ip_key);


--
-- Name: admin_menu_super_admin_only admin_menu_super_admin_only_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_menu_super_admin_only
    ADD CONSTRAINT admin_menu_super_admin_only_pkey PRIMARY KEY (menu_key);


--
-- Name: admin_recovery_code admin_recovery_code_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_recovery_code
    ADD CONSTRAINT admin_recovery_code_pkey PRIMARY KEY (id);


--
-- Name: admin_role admin_role_name_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_role
    ADD CONSTRAINT admin_role_name_ux UNIQUE (name);


--
-- Name: admin_role_permission admin_role_permission_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_role_permission
    ADD CONSTRAINT admin_role_permission_pkey PRIMARY KEY (id);


--
-- Name: admin_role_permission admin_role_permission_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_role_permission
    ADD CONSTRAINT admin_role_permission_ux UNIQUE (admin_role_id, menu_key, action);


--
-- Name: admin_role admin_role_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_role
    ADD CONSTRAINT admin_role_pkey PRIMARY KEY (id);


--
-- Name: admin_token admin_token_hash_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_token
    ADD CONSTRAINT admin_token_hash_ux UNIQUE (token_hash);


--
-- Name: admin_token admin_token_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_token
    ADD CONSTRAINT admin_token_pkey PRIMARY KEY (id);


--
-- Name: admin_user admin_user_handle_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_user
    ADD CONSTRAINT admin_user_handle_ux UNIQUE (webauthn_user_handle);


--
-- Name: admin_user admin_user_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_user
    ADD CONSTRAINT admin_user_pkey PRIMARY KEY (id);


--
-- Name: admin_user admin_user_username_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_user
    ADD CONSTRAINT admin_user_username_ux UNIQUE (username);


--
-- Name: ai_action_nonce ai_action_nonce_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.ai_action_nonce
    ADD CONSTRAINT ai_action_nonce_pkey PRIMARY KEY (nonce);


--
-- Name: ai_assist ai_assist_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.ai_assist
    ADD CONSTRAINT ai_assist_pkey PRIMARY KEY (owner_type, owner_id);


--
-- Name: ai_assistant_stat ai_assistant_stat_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.ai_assistant_stat
    ADD CONSTRAINT ai_assistant_stat_pkey PRIMARY KEY (day, profile, event);


--
-- Name: ai_usage ai_usage_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.ai_usage
    ADD CONSTRAINT ai_usage_pkey PRIMARY KEY (id);


--
-- Name: app_start app_start_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.app_start
    ADD CONSTRAINT app_start_pkey PRIMARY KEY (id);


--
-- Name: backup_exclusion backup_exclusion_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.backup_exclusion
    ADD CONSTRAINT backup_exclusion_pk PRIMARY KEY (schema_name, table_name);


--
-- Name: board_category_name board_category_name_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.board_category_name
    ADD CONSTRAINT board_category_name_pk PRIMARY KEY (category_id, locale);


--
-- Name: board_category board_category_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.board_category
    ADD CONSTRAINT board_category_pkey PRIMARY KEY (id);


--
-- Name: board_description board_description_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.board_description
    ADD CONSTRAINT board_description_pk PRIMARY KEY (board_id, locale);


--
-- Name: board board_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.board
    ADD CONSTRAINT board_pkey PRIMARY KEY (id);


--
-- Name: board_post board_post_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.board_post
    ADD CONSTRAINT board_post_pkey PRIMARY KEY (id);


--
-- Name: board board_slug_uq; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.board
    ADD CONSTRAINT board_slug_uq UNIQUE (slug);


--
-- Name: comment_banned_word comment_banned_word_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_banned_word
    ADD CONSTRAINT comment_banned_word_pkey PRIMARY KEY (id);


--
-- Name: comment_banned_word comment_banned_word_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_banned_word
    ADD CONSTRAINT comment_banned_word_ux UNIQUE (word);


--
-- Name: comment_block comment_block_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_block
    ADD CONSTRAINT comment_block_pkey PRIMARY KEY (id);


--
-- Name: comment_delete_token comment_delete_token_hash_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_delete_token
    ADD CONSTRAINT comment_delete_token_hash_ux UNIQUE (token_hash);


--
-- Name: comment_delete_token comment_delete_token_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_delete_token
    ADD CONSTRAINT comment_delete_token_pkey PRIMARY KEY (id);


--
-- Name: comment comment_depth_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment
    ADD CONSTRAINT comment_depth_ux UNIQUE (id, depth);


--
-- Name: comment_email_code comment_email_code_binding_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_email_code
    ADD CONSTRAINT comment_email_code_binding_ux UNIQUE (binding_hash);


--
-- Name: comment_email_code comment_email_code_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_email_code
    ADD CONSTRAINT comment_email_code_pkey PRIMARY KEY (id);


--
-- Name: comment_incident_recipient comment_incident_recipient_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_incident_recipient
    ADD CONSTRAINT comment_incident_recipient_pkey PRIMARY KEY (id);


--
-- Name: comment_incident_recipient comment_incident_recipient_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_incident_recipient
    ADD CONSTRAINT comment_incident_recipient_ux UNIQUE (notice_id, comment_id);


--
-- Name: comment_member_author comment_member_author_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_member_author
    ADD CONSTRAINT comment_member_author_pkey PRIMARY KEY (comment_id);


--
-- Name: comment_member_setting comment_member_setting_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_member_setting
    ADD CONSTRAINT comment_member_setting_pkey PRIMARY KEY (member_id);


--
-- Name: comment_notice_item comment_notice_item_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_notice_item
    ADD CONSTRAINT comment_notice_item_pkey PRIMARY KEY (comment_id);


--
-- Name: comment_notice comment_notice_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_notice
    ADD CONSTRAINT comment_notice_pkey PRIMARY KEY (id);


--
-- Name: comment comment_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment
    ADD CONSTRAINT comment_pkey PRIMARY KEY (id);


--
-- Name: comment_target_setting comment_target_setting_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_target_setting
    ADD CONSTRAINT comment_target_setting_pkey PRIMARY KEY (owner_type, scope);


--
-- Name: comment_thread comment_thread_owner_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_thread
    ADD CONSTRAINT comment_thread_owner_ux UNIQUE (owner_type, owner_id);


--
-- Name: comment_thread comment_thread_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_thread
    ADD CONSTRAINT comment_thread_pkey PRIMARY KEY (id);


--
-- Name: content_purge_hold content_purge_hold_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.content_purge_hold
    ADD CONSTRAINT content_purge_hold_pk PRIMARY KEY (owner_type, owner_id);


--
-- Name: content_tag content_tag_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.content_tag
    ADD CONSTRAINT content_tag_pk PRIMARY KEY (owner_type, owner_id, tag_key);


--
-- Name: exposure_allow_value exposure_allow_value_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.exposure_allow_value
    ADD CONSTRAINT exposure_allow_value_pkey PRIMARY KEY (id);


--
-- Name: exposure_finding_item exposure_finding_item_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.exposure_finding_item
    ADD CONSTRAINT exposure_finding_item_pkey PRIMARY KEY (finding_id, field, kind, grade);


--
-- Name: exposure_finding exposure_finding_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.exposure_finding
    ADD CONSTRAINT exposure_finding_pkey PRIMARY KEY (id);


--
-- Name: exposure_finding exposure_finding_target_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.exposure_finding
    ADD CONSTRAINT exposure_finding_target_ux UNIQUE (target_type, target_id);


--
-- Name: exposure_scan_cursor exposure_scan_cursor_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.exposure_scan_cursor
    ADD CONSTRAINT exposure_scan_cursor_pkey PRIMARY KEY (target_type);


--
-- Name: file_link file_link_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_link
    ADD CONSTRAINT file_link_pkey PRIMARY KEY (id);


--
-- Name: file_link file_link_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_link
    ADD CONSTRAINT file_link_ux UNIQUE (owner_type, owner_id, role, file_id);


--
-- Name: file_og_job file_og_job_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_og_job
    ADD CONSTRAINT file_og_job_pkey PRIMARY KEY (id);


--
-- Name: file_og_job file_og_job_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_og_job
    ADD CONSTRAINT file_og_job_ux UNIQUE (file_id, variant_name);


--
-- Name: file_owner file_owner_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_owner
    ADD CONSTRAINT file_owner_pk PRIMARY KEY (owner_type, owner_id);


--
-- Name: file file_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file
    ADD CONSTRAINT file_pkey PRIMARY KEY (id);


--
-- Name: file file_public_id_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file
    ADD CONSTRAINT file_public_id_ux UNIQUE (public_id);


--
-- Name: file_purge_job file_purge_job_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_purge_job
    ADD CONSTRAINT file_purge_job_pkey PRIMARY KEY (id);


--
-- Name: file file_storage_key_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file
    ADD CONSTRAINT file_storage_key_ux UNIQUE (storage_key);


--
-- Name: file_upload_block_alert file_upload_block_alert_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_upload_block_alert
    ADD CONSTRAINT file_upload_block_alert_pkey PRIMARY KEY (id);


--
-- Name: file_variant file_variant_name_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_variant
    ADD CONSTRAINT file_variant_name_ux UNIQUE (file_id, name);


--
-- Name: file_variant file_variant_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_variant
    ADD CONSTRAINT file_variant_pkey PRIMARY KEY (id);


--
-- Name: file_variant file_variant_storage_key_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_variant
    ADD CONSTRAINT file_variant_storage_key_ux UNIQUE (storage_key);


--
-- Name: file_vault file_vault_name_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_vault
    ADD CONSTRAINT file_vault_name_ux UNIQUE (vault_name);


--
-- Name: file_vault file_vault_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_vault
    ADD CONSTRAINT file_vault_pkey PRIMARY KEY (id);


--
-- Name: form_reply_token form_reply_token_hash_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.form_reply_token
    ADD CONSTRAINT form_reply_token_hash_ux UNIQUE (token_hash);


--
-- Name: form_reply_token form_reply_token_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.form_reply_token
    ADD CONSTRAINT form_reply_token_pkey PRIMARY KEY (id);


--
-- Name: form_submission form_submission_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.form_submission
    ADD CONSTRAINT form_submission_pkey PRIMARY KEY (id);


--
-- Name: host_job_missing host_job_missing_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.host_job_missing
    ADD CONSTRAINT host_job_missing_pkey PRIMARY KEY (job);


--
-- Name: image_slot_state image_slot_state_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.image_slot_state
    ADD CONSTRAINT image_slot_state_pkey PRIMARY KEY (name);


--
-- Name: internal_plan_omission internal_plan_omission_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.internal_plan_omission
    ADD CONSTRAINT internal_plan_omission_pkey PRIMARY KEY (id);


--
-- Name: internal_plan_read internal_plan_read_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.internal_plan_read
    ADD CONSTRAINT internal_plan_read_pk PRIMARY KEY (admin_user_id);


--
-- Name: ip_access_rule ip_access_rule_kind_cidr_uq; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.ip_access_rule
    ADD CONSTRAINT ip_access_rule_kind_cidr_uq UNIQUE (kind, cidr);


--
-- Name: ip_access_rule ip_access_rule_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.ip_access_rule
    ADD CONSTRAINT ip_access_rule_pkey PRIMARY KEY (id);


--
-- Name: launch_step_deferral launch_step_deferral_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.launch_step_deferral
    ADD CONSTRAINT launch_step_deferral_pkey PRIMARY KEY (step);


--
-- Name: legal_profile_applied legal_profile_applied_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.legal_profile_applied
    ADD CONSTRAINT legal_profile_applied_pkey PRIMARY KEY (id);


--
-- Name: legal_request_contact legal_request_contact_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.legal_request_contact
    ADD CONSTRAINT legal_request_contact_pkey PRIMARY KEY (request_id, kind);


--
-- Name: legal_request_event legal_request_event_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.legal_request_event
    ADD CONSTRAINT legal_request_event_pkey PRIMARY KEY (id);


--
-- Name: legal_request_file legal_request_file_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.legal_request_file
    ADD CONSTRAINT legal_request_file_pkey PRIMARY KEY (id);


--
-- Name: legal_request_file legal_request_file_vault_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.legal_request_file
    ADD CONSTRAINT legal_request_file_vault_ux UNIQUE (request_id, vault_id);


--
-- Name: legal_request legal_request_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.legal_request
    ADD CONSTRAINT legal_request_pkey PRIMARY KEY (id);


--
-- Name: legal_request_target legal_request_target_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.legal_request_target
    ADD CONSTRAINT legal_request_target_pkey PRIMARY KEY (id);


--
-- Name: legal_request_target legal_request_target_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.legal_request_target
    ADD CONSTRAINT legal_request_target_ux UNIQUE (request_id, target_type, target_id);


--
-- Name: mail_batch mail_batch_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.mail_batch
    ADD CONSTRAINT mail_batch_pkey PRIMARY KEY (id);


--
-- Name: mail_health mail_health_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.mail_health
    ADD CONSTRAINT mail_health_pkey PRIMARY KEY (id);


--
-- Name: mail_outbox mail_outbox_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.mail_outbox
    ADD CONSTRAINT mail_outbox_pkey PRIMARY KEY (id);


--
-- Name: maintenance_preview_link maintenance_preview_link_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.maintenance_preview_link
    ADD CONSTRAINT maintenance_preview_link_pkey PRIMARY KEY (id);


--
-- Name: maintenance_preview_link maintenance_preview_link_token_hash_key; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.maintenance_preview_link
    ADD CONSTRAINT maintenance_preview_link_token_hash_key UNIQUE (token_hash);


--
-- Name: maintenance_preview_round maintenance_preview_round_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.maintenance_preview_round
    ADD CONSTRAINT maintenance_preview_round_pkey PRIMARY KEY (round);


--
-- Name: maintenance_schedule maintenance_schedule_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.maintenance_schedule
    ADD CONSTRAINT maintenance_schedule_pkey PRIMARY KEY (id);


--
-- Name: member_consent member_consent_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_consent
    ADD CONSTRAINT member_consent_pkey PRIMARY KEY (id);


--
-- Name: member_credential member_credential_id_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_credential
    ADD CONSTRAINT member_credential_id_ux UNIQUE (credential_id);


--
-- Name: member_credential member_credential_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_credential
    ADD CONSTRAINT member_credential_pkey PRIMARY KEY (id);


--
-- Name: member_email_code member_email_code_binding_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_email_code
    ADD CONSTRAINT member_email_code_binding_ux UNIQUE (binding_hash, purpose);


--
-- Name: member_email_code member_email_code_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_email_code
    ADD CONSTRAINT member_email_code_pkey PRIMARY KEY (id);


--
-- Name: member member_email_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member
    ADD CONSTRAINT member_email_ux UNIQUE (email);


--
-- Name: member_guardian member_guardian_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_guardian
    ADD CONSTRAINT member_guardian_pkey PRIMARY KEY (member_id);


--
-- Name: member_identity member_identity_di_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_identity
    ADD CONSTRAINT member_identity_di_ux UNIQUE (di_hmac);


--
-- Name: member_identity member_identity_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_identity
    ADD CONSTRAINT member_identity_pkey PRIMARY KEY (member_id);


--
-- Name: member_incident_recipient member_incident_recipient_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_incident_recipient
    ADD CONSTRAINT member_incident_recipient_pkey PRIMARY KEY (id);


--
-- Name: member_incident_recipient member_incident_recipient_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_incident_recipient
    ADD CONSTRAINT member_incident_recipient_ux UNIQUE (notice_id, member_id);


--
-- Name: member_invite member_invite_email_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_invite
    ADD CONSTRAINT member_invite_email_ux UNIQUE (email);


--
-- Name: member_invite member_invite_hash_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_invite
    ADD CONSTRAINT member_invite_hash_ux UNIQUE (token_hash);


--
-- Name: member_invite member_invite_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_invite
    ADD CONSTRAINT member_invite_pkey PRIMARY KEY (id);


--
-- Name: member_job_state member_job_state_job_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_job_state
    ADD CONSTRAINT member_job_state_job_ux UNIQUE (job);


--
-- Name: member_job_state member_job_state_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_job_state
    ADD CONSTRAINT member_job_state_pkey PRIMARY KEY (id);


--
-- Name: member_keep_login member_keep_login_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_keep_login
    ADD CONSTRAINT member_keep_login_pkey PRIMARY KEY (id);


--
-- Name: member_keep_login member_keep_login_series_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_keep_login
    ADD CONSTRAINT member_keep_login_series_ux UNIQUE (series_hash);


--
-- Name: member_login_ip member_login_ip_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_login_ip
    ADD CONSTRAINT member_login_ip_pkey PRIMARY KEY (id);


--
-- Name: member_login_ip member_login_ip_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_login_ip
    ADD CONSTRAINT member_login_ip_ux UNIQUE (member_id, ip_hash);


--
-- Name: member member_nickname_key_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member
    ADD CONSTRAINT member_nickname_key_ux UNIQUE (nickname_key);


--
-- Name: member_passkey_handle member_passkey_handle_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_passkey_handle
    ADD CONSTRAINT member_passkey_handle_pkey PRIMARY KEY (member_id);


--
-- Name: member_passkey_handle member_passkey_handle_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_passkey_handle
    ADD CONSTRAINT member_passkey_handle_ux UNIQUE (user_handle);


--
-- Name: member member_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member
    ADD CONSTRAINT member_pkey PRIMARY KEY (id);


--
-- Name: member_reset_notice member_reset_notice_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_reset_notice
    ADD CONSTRAINT member_reset_notice_pkey PRIMARY KEY (member_id);


--
-- Name: member_scheduled_suspension member_scheduled_suspension_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_scheduled_suspension
    ADD CONSTRAINT member_scheduled_suspension_pkey PRIMARY KEY (id);


--
-- Name: member_session member_session_hash_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_session
    ADD CONSTRAINT member_session_hash_ux UNIQUE (token_hash);


--
-- Name: member_session member_session_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_session
    ADD CONSTRAINT member_session_pkey PRIMARY KEY (id);


--
-- Name: member_social member_social_account_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_social
    ADD CONSTRAINT member_social_account_ux UNIQUE (provider, provider_user_id);


--
-- Name: member_social member_social_member_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_social
    ADD CONSTRAINT member_social_member_ux UNIQUE (member_id, provider);


--
-- Name: member_social member_social_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_social
    ADD CONSTRAINT member_social_pkey PRIMARY KEY (id);


--
-- Name: member_terms_history member_terms_history_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_terms_history
    ADD CONSTRAINT member_terms_history_pk PRIMARY KEY (member_id, version);


--
-- Name: member_token member_token_hash_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_token
    ADD CONSTRAINT member_token_hash_ux UNIQUE (token_hash);


--
-- Name: member_token member_token_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_token
    ADD CONSTRAINT member_token_pkey PRIMARY KEY (id);


--
-- Name: member_upload member_upload_file_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_upload
    ADD CONSTRAINT member_upload_file_ux UNIQUE (file_public_id);


--
-- Name: member_upload member_upload_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_upload
    ADD CONSTRAINT member_upload_pkey PRIMARY KEY (id);


--
-- Name: member_usage_notice_refusal member_usage_notice_refusal_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_usage_notice_refusal
    ADD CONSTRAINT member_usage_notice_refusal_pkey PRIMARY KEY (member_id);


--
-- Name: policy_document policy_document_kind_version_uq; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.policy_document
    ADD CONSTRAINT policy_document_kind_version_uq UNIQUE (kind, version);


--
-- Name: policy_document policy_document_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.policy_document
    ADD CONSTRAINT policy_document_pkey PRIMARY KEY (id);


--
-- Name: popup_zone_item popup_zone_item_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.popup_zone_item
    ADD CONSTRAINT popup_zone_item_pkey PRIMARY KEY (id);


--
-- Name: privacy_incident_form_recipient privacy_incident_form_recipient_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_incident_form_recipient
    ADD CONSTRAINT privacy_incident_form_recipient_pkey PRIMARY KEY (id);


--
-- Name: privacy_incident_form_recipient privacy_incident_form_recipient_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_incident_form_recipient
    ADD CONSTRAINT privacy_incident_form_recipient_ux UNIQUE (notice_id, submission_id);


--
-- Name: privacy_incident_notice privacy_incident_notice_batch_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_incident_notice
    ADD CONSTRAINT privacy_incident_notice_batch_ux UNIQUE (mail_batch_id);


--
-- Name: privacy_incident_notice_draft privacy_incident_notice_draft_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_incident_notice_draft
    ADD CONSTRAINT privacy_incident_notice_draft_pkey PRIMARY KEY (incident_id);


--
-- Name: privacy_incident_notice privacy_incident_notice_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_incident_notice
    ADD CONSTRAINT privacy_incident_notice_pkey PRIMARY KEY (id);


--
-- Name: privacy_incident privacy_incident_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_incident
    ADD CONSTRAINT privacy_incident_pkey PRIMARY KEY (id);


--
-- Name: privacy_provision privacy_provision_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_provision
    ADD CONSTRAINT privacy_provision_pkey PRIMARY KEY (id);


--
-- Name: privacy_provision_scope privacy_provision_scope_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_provision_scope
    ADD CONSTRAINT privacy_provision_scope_pkey PRIMARY KEY (id);


--
-- Name: privacy_provision_subject privacy_provision_subject_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_provision_subject
    ADD CONSTRAINT privacy_provision_subject_pkey PRIMARY KEY (scope_id, subject_type, subject_id);


--
-- Name: privacy_recipient privacy_recipient_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_recipient
    ADD CONSTRAINT privacy_recipient_pkey PRIMARY KEY (id);


--
-- Name: privacy_recipient_revision privacy_recipient_revision_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_recipient_revision
    ADD CONSTRAINT privacy_recipient_revision_pkey PRIMARY KEY (recipient_id, revision);


--
-- Name: privacy_request_content privacy_request_content_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_request_content
    ADD CONSTRAINT privacy_request_content_pkey PRIMARY KEY (id);


--
-- Name: privacy_request_content privacy_request_content_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_request_content
    ADD CONSTRAINT privacy_request_content_ux UNIQUE (request_id, content_type, content_id);


--
-- Name: privacy_request privacy_request_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_request
    ADD CONSTRAINT privacy_request_pkey PRIMARY KEY (id);


--
-- Name: privacy_request_recipient_check privacy_request_recipient_check_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_request_recipient_check
    ADD CONSTRAINT privacy_request_recipient_check_pkey PRIMARY KEY (request_id, recipient_id);


--
-- Name: privacy_request_subject privacy_request_subject_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_request_subject
    ADD CONSTRAINT privacy_request_subject_pkey PRIMARY KEY (request_id, subject_type, subject_id);


--
-- Name: privacy_request_unlisted_check privacy_request_unlisted_check_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_request_unlisted_check
    ADD CONSTRAINT privacy_request_unlisted_check_pkey PRIMARY KEY (request_id, provision_id);


--
-- Name: privacy_request_withdrawn privacy_request_withdrawn_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_request_withdrawn
    ADD CONSTRAINT privacy_request_withdrawn_pkey PRIMARY KEY (request_id);


--
-- Name: rate_limit rate_limit_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.rate_limit
    ADD CONSTRAINT rate_limit_pk PRIMARY KEY (kind, client_key);


--
-- Name: redirect redirect_old_path_uq; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.redirect
    ADD CONSTRAINT redirect_old_path_uq UNIQUE (old_path);


--
-- Name: redirect redirect_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.redirect
    ADD CONSTRAINT redirect_pkey PRIMARY KEY (id);


--
-- Name: replay_run replay_run_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.replay_run
    ADD CONSTRAINT replay_run_pkey PRIMARY KEY (id);


--
-- Name: report_contact report_contact_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.report_contact
    ADD CONSTRAINT report_contact_pkey PRIMARY KEY (report_id);


--
-- Name: report report_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.report
    ADD CONSTRAINT report_pkey PRIMARY KEY (id);


--
-- Name: retention_hold_grace retention_hold_grace_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.retention_hold_grace
    ADD CONSTRAINT retention_hold_grace_pkey PRIMARY KEY (id);


--
-- Name: retention_hold retention_hold_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.retention_hold
    ADD CONSTRAINT retention_hold_pkey PRIMARY KEY (id);


--
-- Name: retention_setting_applied retention_setting_applied_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.retention_setting_applied
    ADD CONSTRAINT retention_setting_applied_pkey PRIMARY KEY (name);


--
-- Name: scheduled_publish_failure scheduled_publish_failure_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.scheduled_publish_failure
    ADD CONSTRAINT scheduled_publish_failure_pk PRIMARY KEY (owner_type, owner_id);


--
-- Name: schema_history_ai schema_history_ai_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.schema_history_ai
    ADD CONSTRAINT schema_history_ai_pk PRIMARY KEY (installed_rank);


--
-- Name: schema_history_board schema_history_board_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.schema_history_board
    ADD CONSTRAINT schema_history_board_pk PRIMARY KEY (installed_rank);


--
-- Name: schema_history_comment_member schema_history_comment_member_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.schema_history_comment_member
    ADD CONSTRAINT schema_history_comment_member_pk PRIMARY KEY (installed_rank);


--
-- Name: schema_history_comment schema_history_comment_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.schema_history_comment
    ADD CONSTRAINT schema_history_comment_pk PRIMARY KEY (installed_rank);


--
-- Name: schema_history_member schema_history_member_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.schema_history_member
    ADD CONSTRAINT schema_history_member_pk PRIMARY KEY (installed_rank);


--
-- Name: schema_history_moderation schema_history_moderation_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.schema_history_moderation
    ADD CONSTRAINT schema_history_moderation_pk PRIMARY KEY (installed_rank);


--
-- Name: schema_history schema_history_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.schema_history
    ADD CONSTRAINT schema_history_pk PRIMARY KEY (installed_rank);


--
-- Name: setting setting_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.setting
    ADD CONSTRAINT setting_pk PRIMARY KEY (key, locale);


--
-- Name: shedlock shedlock_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.shedlock
    ADD CONSTRAINT shedlock_pkey PRIMARY KEY (name);


--
-- Name: site_holiday_check site_holiday_check_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.site_holiday_check
    ADD CONSTRAINT site_holiday_check_pkey PRIMARY KEY (holiday_year);


--
-- Name: site_holiday site_holiday_day_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.site_holiday
    ADD CONSTRAINT site_holiday_day_ux UNIQUE (holiday_on);


--
-- Name: site_holiday site_holiday_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.site_holiday
    ADD CONSTRAINT site_holiday_pkey PRIMARY KEY (id);


--
-- Name: spring_session_attributes spring_session_attributes_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.spring_session_attributes
    ADD CONSTRAINT spring_session_attributes_pk PRIMARY KEY (session_primary_id, attribute_name);


--
-- Name: spring_session spring_session_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.spring_session
    ADD CONSTRAINT spring_session_pk PRIMARY KEY (primary_id);


--
-- Name: trash_retention_restart trash_retention_restart_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.trash_retention_restart
    ADD CONSTRAINT trash_retention_restart_pkey PRIMARY KEY (id);


--
-- Name: view_count view_count_pk; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.view_count
    ADD CONSTRAINT view_count_pk PRIMARY KEY (owner_type, owner_id);


--
-- Name: work_hours_day work_hours_day_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.work_hours_day
    ADD CONSTRAINT work_hours_day_pkey PRIMARY KEY (work_hours_id, day_of_week);


--
-- Name: work_hours_exemption work_hours_exemption_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.work_hours_exemption
    ADD CONSTRAINT work_hours_exemption_pkey PRIMARY KEY (id);


--
-- Name: work_hours work_hours_from_ux; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.work_hours
    ADD CONSTRAINT work_hours_from_ux UNIQUE (effective_from);


--
-- Name: work_hours work_hours_pkey; Type: CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.work_hours
    ADD CONSTRAINT work_hours_pkey PRIMARY KEY (id);


--
-- Name: access_review access_review_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.access_review
    ADD CONSTRAINT access_review_pkey PRIMARY KEY (id);


--
-- Name: account_review_item account_review_item_account_uq; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.account_review_item
    ADD CONSTRAINT account_review_item_account_uq UNIQUE (account_review_id, admin_user_id);


--
-- Name: account_review_item account_review_item_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.account_review_item
    ADD CONSTRAINT account_review_item_pkey PRIMARY KEY (id);


--
-- Name: account_review account_review_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.account_review
    ADD CONSTRAINT account_review_pkey PRIMARY KEY (id);


--
-- Name: audit_check audit_check_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.audit_check
    ADD CONSTRAINT audit_check_pkey PRIMARY KEY (id);


--
-- Name: audit_log audit_log_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.audit_log
    ADD CONSTRAINT audit_log_pkey PRIMARY KEY (id);


--
-- Name: audit_seal audit_seal_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.audit_seal
    ADD CONSTRAINT audit_seal_pkey PRIMARY KEY (seq);


--
-- Name: dormant_account_keep dormant_account_keep_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.dormant_account_keep
    ADD CONSTRAINT dormant_account_keep_pkey PRIMARY KEY (id);


--
-- Name: malware_scan_log malware_scan_log_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.malware_scan_log
    ADD CONSTRAINT malware_scan_log_pkey PRIMARY KEY (id);


--
-- Name: malware_scan_log malware_scan_log_result_uq; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.malware_scan_log
    ADD CONSTRAINT malware_scan_log_result_uq UNIQUE (kind, finished_at);


--
-- Name: plan_review_action plan_review_action_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.plan_review_action
    ADD CONSTRAINT plan_review_action_pkey PRIMARY KEY (id);


--
-- Name: plan_review_item plan_review_item_key_uq; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.plan_review_item
    ADD CONSTRAINT plan_review_item_key_uq UNIQUE (plan_review_id, item_key);


--
-- Name: plan_review_item plan_review_item_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.plan_review_item
    ADD CONSTRAINT plan_review_item_pkey PRIMARY KEY (id);


--
-- Name: plan_review plan_review_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.plan_review
    ADD CONSTRAINT plan_review_pkey PRIMARY KEY (id);


--
-- Name: privacy_training_attendee privacy_training_attendee_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.privacy_training_attendee
    ADD CONSTRAINT privacy_training_attendee_pkey PRIMARY KEY (id);


--
-- Name: privacy_training_attendee privacy_training_attendee_uq; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.privacy_training_attendee
    ADD CONSTRAINT privacy_training_attendee_uq UNIQUE (privacy_training_id, admin_user_id);


--
-- Name: privacy_training privacy_training_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.privacy_training
    ADD CONSTRAINT privacy_training_pkey PRIMARY KEY (id);


--
-- Name: scale_duty_check scale_duty_check_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.scale_duty_check
    ADD CONSTRAINT scale_duty_check_pkey PRIMARY KEY (id);


--
-- Name: usage_notice usage_notice_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.usage_notice
    ADD CONSTRAINT usage_notice_pkey PRIMARY KEY (id);


--
-- Name: usage_notice_target usage_notice_target_pkey; Type: CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.usage_notice_target
    ADD CONSTRAINT usage_notice_target_pkey PRIMARY KEY (id);


--
-- Name: hold_snapshot_file hold_snapshot_file_pkey; Type: CONSTRAINT; Schema: kasl_retained; Owner: migrator
--

ALTER TABLE ONLY kasl_retained.hold_snapshot_file
    ADD CONSTRAINT hold_snapshot_file_pkey PRIMARY KEY (id);


--
-- Name: hold_snapshot_file hold_snapshot_file_vault_uq; Type: CONSTRAINT; Schema: kasl_retained; Owner: migrator
--

ALTER TABLE ONLY kasl_retained.hold_snapshot_file
    ADD CONSTRAINT hold_snapshot_file_vault_uq UNIQUE (vault_name);


--
-- Name: hold_snapshot hold_snapshot_pkey; Type: CONSTRAINT; Schema: kasl_retained; Owner: migrator
--

ALTER TABLE ONLY kasl_retained.hold_snapshot
    ADD CONSTRAINT hold_snapshot_pkey PRIMARY KEY (id);


--
-- Name: hold_snapshot hold_snapshot_target_uq; Type: CONSTRAINT; Schema: kasl_retained; Owner: migrator
--

ALTER TABLE ONLY kasl_retained.hold_snapshot
    ADD CONSTRAINT hold_snapshot_target_uq UNIQUE (hold_id, target_type, target_id);


--
-- Name: trade_record trade_record_pkey; Type: CONSTRAINT; Schema: kasl_retained; Owner: migrator
--

ALTER TABLE ONLY kasl_retained.trade_record
    ADD CONSTRAINT trade_record_pkey PRIMARY KEY (id);


--
-- Name: trade_record trade_record_source_uq; Type: CONSTRAINT; Schema: kasl_retained; Owner: migrator
--

ALTER TABLE ONLY kasl_retained.trade_record
    ADD CONSTRAINT trade_record_source_uq UNIQUE (source_key, source_id, kinds);


--
-- Name: example_ordered example_ordered_pkey; Type: CONSTRAINT; Schema: site; Owner: migrator
--

ALTER TABLE ONLY site.example_ordered
    ADD CONSTRAINT example_ordered_pkey PRIMARY KEY (id);


--
-- Name: example_page example_page_locale_ux; Type: CONSTRAINT; Schema: site; Owner: migrator
--

ALTER TABLE ONLY site.example_page
    ADD CONSTRAINT example_page_locale_ux UNIQUE (locale);


--
-- Name: example_page example_page_pkey; Type: CONSTRAINT; Schema: site; Owner: migrator
--

ALTER TABLE ONLY site.example_page
    ADD CONSTRAINT example_page_pkey PRIMARY KEY (id);


--
-- Name: example_post example_post_pkey; Type: CONSTRAINT; Schema: site; Owner: migrator
--

ALTER TABLE ONLY site.example_post
    ADD CONSTRAINT example_post_pkey PRIMARY KEY (id);


--
-- Name: member_post member_post_pkey; Type: CONSTRAINT; Schema: site; Owner: migrator
--

ALTER TABLE ONLY site.member_post
    ADD CONSTRAINT member_post_pkey PRIMARY KEY (id);


--
-- Name: sample_order sample_order_number_uq; Type: CONSTRAINT; Schema: site; Owner: migrator
--

ALTER TABLE ONLY site.sample_order
    ADD CONSTRAINT sample_order_number_uq UNIQUE (order_number);


--
-- Name: sample_order sample_order_pkey; Type: CONSTRAINT; Schema: site; Owner: migrator
--

ALTER TABLE ONLY site.sample_order
    ADD CONSTRAINT sample_order_pkey PRIMARY KEY (id);


--
-- Name: schema_history_example_ordered schema_history_example_ordered_pk; Type: CONSTRAINT; Schema: site; Owner: migrator
--

ALTER TABLE ONLY site.schema_history_example_ordered
    ADD CONSTRAINT schema_history_example_ordered_pk PRIMARY KEY (installed_rank);


--
-- Name: schema_history_example_page schema_history_example_page_pk; Type: CONSTRAINT; Schema: site; Owner: migrator
--

ALTER TABLE ONLY site.schema_history_example_page
    ADD CONSTRAINT schema_history_example_page_pk PRIMARY KEY (installed_rank);


--
-- Name: schema_history_example_post schema_history_example_post_pk; Type: CONSTRAINT; Schema: site; Owner: migrator
--

ALTER TABLE ONLY site.schema_history_example_post
    ADD CONSTRAINT schema_history_example_post_pk PRIMARY KEY (installed_rank);


--
-- Name: schema_history_member_post schema_history_member_post_pk; Type: CONSTRAINT; Schema: site; Owner: migrator
--

ALTER TABLE ONLY site.schema_history_member_post
    ADD CONSTRAINT schema_history_member_post_pk PRIMARY KEY (installed_rank);


--
-- Name: schema_history_sample_order schema_history_sample_order_pk; Type: CONSTRAINT; Schema: site; Owner: migrator
--

ALTER TABLE ONLY site.schema_history_sample_order
    ADD CONSTRAINT schema_history_sample_order_pk PRIMARY KEY (installed_rank);


--
-- Name: accessibility_mark_single_ux; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE UNIQUE INDEX accessibility_mark_single_ux ON kasl.accessibility_mark USING btree ((true));


--
-- Name: admin_credential_user_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX admin_credential_user_ix ON kasl.admin_credential USING btree (admin_user_id);


--
-- Name: admin_recovery_code_user_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX admin_recovery_code_user_ix ON kasl.admin_recovery_code USING btree (admin_user_id);


--
-- Name: admin_role_system_ux; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE UNIQUE INDEX admin_role_system_ux ON kasl.admin_role USING btree (system) WHERE system;


--
-- Name: admin_token_recovery_code_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX admin_token_recovery_code_ix ON kasl.admin_token USING btree (recovery_code_id) WHERE (recovery_code_id IS NOT NULL);


--
-- Name: admin_token_user_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX admin_token_user_ix ON kasl.admin_token USING btree (admin_user_id);


--
-- Name: admin_user_role_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX admin_user_role_ix ON kasl.admin_user USING btree (admin_role_id);


--
-- Name: ai_action_nonce_expires_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX ai_action_nonce_expires_ix ON kasl.ai_action_nonce USING btree (expires_at);


--
-- Name: ai_usage_actor_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX ai_usage_actor_ix ON kasl.ai_usage USING btree (actor_id, started_at);


--
-- Name: ai_usage_profile_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX ai_usage_profile_ix ON kasl.ai_usage USING btree (profile, started_at);


--
-- Name: ai_usage_started_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX ai_usage_started_ix ON kasl.ai_usage USING btree (started_at);


--
-- Name: board_category_board_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX board_category_board_ix ON kasl.board_category USING btree (board_id, sort_order);


--
-- Name: board_post_board_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX board_post_board_ix ON kasl.board_post USING btree (board_id, id DESC);


--
-- Name: board_post_category_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX board_post_category_ix ON kasl.board_post USING btree (category_id) WHERE (category_id IS NOT NULL);


--
-- Name: board_post_public_all_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX board_post_public_all_ix ON kasl.board_post USING btree (locale, pinned DESC, published_at DESC, id DESC) WHERE ((status = 'PUBLISHED'::text) AND (deleted_at IS NULL));


--
-- Name: board_post_public_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX board_post_public_ix ON kasl.board_post USING btree (board_id, locale, pinned DESC, published_at DESC, id DESC) WHERE ((status = 'PUBLISHED'::text) AND (deleted_at IS NULL));


--
-- Name: board_post_scheduled_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX board_post_scheduled_ix ON kasl.board_post USING btree (scheduled_at) WHERE (status = 'SCHEDULED'::text);


--
-- Name: board_post_translation_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX board_post_translation_ix ON kasl.board_post USING btree (translation_group_id) WHERE (translation_group_id IS NOT NULL);


--
-- Name: comment_block_ip_hash_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_block_ip_hash_ix ON kasl.comment_block USING btree (ip_hash, until);


--
-- Name: comment_created_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_created_ix ON kasl.comment USING btree (created_at DESC, id DESC);


--
-- Name: comment_delete_token_comment_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_delete_token_comment_ix ON kasl.comment_delete_token USING btree (comment_id);


--
-- Name: comment_delete_token_expires_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_delete_token_expires_ix ON kasl.comment_delete_token USING btree (expires_at);


--
-- Name: comment_deleted_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_deleted_ix ON kasl.comment USING btree (status_changed_at) WHERE (status = 'DELETED'::text);


--
-- Name: comment_email_code_expires_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_email_code_expires_ix ON kasl.comment_email_code USING btree (expires_at);


--
-- Name: comment_incident_recipient_comment_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_incident_recipient_comment_ix ON kasl.comment_incident_recipient USING btree (comment_id);


--
-- Name: comment_ip_hash_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_ip_hash_ix ON kasl.comment USING btree (ip_hash, created_at) WHERE (ip_hash IS NOT NULL);


--
-- Name: comment_member_author_member_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_member_author_member_ix ON kasl.comment_member_author USING btree (member_id);


--
-- Name: comment_notice_due_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_notice_due_ix ON kasl.comment_notice USING btree (first_at) WHERE (sent_at IS NULL);


--
-- Name: comment_notice_item_notice_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_notice_item_notice_ix ON kasl.comment_notice_item USING btree (notice_id);


--
-- Name: comment_notice_parent_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_notice_parent_ix ON kasl.comment_notice USING btree (parent_id) WHERE (parent_id IS NOT NULL);


--
-- Name: comment_notice_post_ux; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE UNIQUE INDEX comment_notice_post_ux ON kasl.comment_notice USING btree (thread_id) WHERE ((sent_at IS NULL) AND (kind = 'POST'::text));


--
-- Name: comment_notice_recipient_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_notice_recipient_ix ON kasl.comment_notice USING btree (recipient_key, sent_at) WHERE (recipient_key IS NOT NULL);


--
-- Name: comment_notice_reply_ux; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE UNIQUE INDEX comment_notice_reply_ux ON kasl.comment_notice USING btree (parent_id) WHERE ((sent_at IS NULL) AND (kind = 'REPLY'::text));


--
-- Name: comment_notice_thread_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_notice_thread_ix ON kasl.comment_notice USING btree (thread_id);


--
-- Name: comment_pending_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_pending_ix ON kasl.comment USING btree (created_at, id) WHERE (status = 'PENDING'::text);


--
-- Name: comment_replies_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_replies_ix ON kasl.comment USING btree (parent_id, id) WHERE (parent_id IS NOT NULL);


--
-- Name: comment_thread_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX comment_thread_ix ON kasl.comment USING btree (thread_id, depth, id);


--
-- Name: content_tag_key_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX content_tag_key_ix ON kasl.content_tag USING btree (owner_type, locale, tag_key);


--
-- Name: exposure_finding_status_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX exposure_finding_status_ix ON kasl.exposure_finding USING btree (status, top_grade, id);


--
-- Name: file_created_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX file_created_ix ON kasl.file USING btree (created_at);


--
-- Name: file_link_file_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX file_link_file_ix ON kasl.file_link USING btree (file_id);


--
-- Name: file_link_requested_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX file_link_requested_ix ON kasl.file_link USING btree (owner_type, owner_id) WHERE (alt_state = 'REQUESTED'::text);


--
-- Name: file_og_job_pending_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX file_og_job_pending_ix ON kasl.file_og_job USING btree (next_attempt_at) WHERE (status = 'PENDING'::text);


--
-- Name: file_purge_job_next_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX file_purge_job_next_ix ON kasl.file_purge_job USING btree (next_attempt_at);


--
-- Name: file_quarantined_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX file_quarantined_ix ON kasl.file USING btree (quarantined_at) WHERE (quarantined_at IS NOT NULL);


--
-- Name: file_sha256_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX file_sha256_ix ON kasl.file USING btree (sha256);


--
-- Name: file_slot_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX file_slot_ix ON kasl.file USING btree (slot, id) WHERE (slot IS NOT NULL);


--
-- Name: file_vault_file_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX file_vault_file_ix ON kasl.file_vault USING btree (file_id);


--
-- Name: file_vault_owner_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX file_vault_owner_ix ON kasl.file_vault USING btree (owner_type, owner_id);


--
-- Name: form_reply_token_expires_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX form_reply_token_expires_ix ON kasl.form_reply_token USING btree (expires_at);


--
-- Name: form_reply_token_submission_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX form_reply_token_submission_ix ON kasl.form_reply_token USING btree (submission_id);


--
-- Name: form_submission_idempotency_ux; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE UNIQUE INDEX form_submission_idempotency_ux ON kasl.form_submission USING btree (form_key, idempotency_key) WHERE (idempotency_key IS NOT NULL);


--
-- Name: form_submission_list_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX form_submission_list_ix ON kasl.form_submission USING btree (form_key, status, id DESC);


--
-- Name: form_submission_member_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX form_submission_member_ix ON kasl.form_submission USING btree (member_id, id DESC) WHERE (member_id IS NOT NULL);


--
-- Name: form_submission_purge_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX form_submission_purge_ix ON kasl.form_submission USING btree (purge_at);


--
-- Name: legal_profile_applied_single_ux; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE UNIQUE INDEX legal_profile_applied_single_ux ON kasl.legal_profile_applied USING btree ((true));


--
-- Name: legal_request_event_request_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX legal_request_event_request_ix ON kasl.legal_request_event USING btree (request_id, id);


--
-- Name: legal_request_file_vault_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX legal_request_file_vault_ix ON kasl.legal_request_file USING btree (vault_id);


--
-- Name: legal_request_intake_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX legal_request_intake_ix ON kasl.legal_request USING btree (intake_no, id);


--
-- Name: legal_request_status_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX legal_request_status_ix ON kasl.legal_request USING btree (status, received_on DESC);


--
-- Name: legal_request_target_author_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX legal_request_target_author_ix ON kasl.legal_request_target USING btree (author_member_id) WHERE (author_member_id IS NOT NULL);


--
-- Name: legal_request_target_report_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX legal_request_target_report_ix ON kasl.legal_request_target USING btree (report_id);


--
-- Name: legal_request_target_target_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX legal_request_target_target_ix ON kasl.legal_request_target USING btree (target_type, target_id);


--
-- Name: mail_outbox_batch_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX mail_outbox_batch_ix ON kasl.mail_outbox USING btree (batch_id) WHERE (batch_id IS NOT NULL);


--
-- Name: mail_outbox_created_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX mail_outbox_created_ix ON kasl.mail_outbox USING btree (created_at);


--
-- Name: mail_outbox_pending_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX mail_outbox_pending_ix ON kasl.mail_outbox USING btree (batch_id, next_attempt_at, id) WHERE (status = 'PENDING'::text);


--
-- Name: maintenance_preview_link_round_idx; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX maintenance_preview_link_round_idx ON kasl.maintenance_preview_link USING btree (round);


--
-- Name: maintenance_schedule_single_ux; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE UNIQUE INDEX maintenance_schedule_single_ux ON kasl.maintenance_schedule USING btree ((true));


--
-- Name: member_consent_active_ux; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE UNIQUE INDEX member_consent_active_ux ON kasl.member_consent USING btree (member_id, item) WHERE (withdrawn_at IS NULL);


--
-- Name: member_consent_member_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_consent_member_ix ON kasl.member_consent USING btree (member_id);


--
-- Name: member_created_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_created_ix ON kasl.member USING btree (created_at DESC, id DESC);


--
-- Name: member_credential_member_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_credential_member_ix ON kasl.member_credential USING btree (member_id);


--
-- Name: member_email_code_expires_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_email_code_expires_ix ON kasl.member_email_code USING btree (expires_at);


--
-- Name: member_email_code_member_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_email_code_member_ix ON kasl.member_email_code USING btree (member_id);


--
-- Name: member_incident_recipient_member_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_incident_recipient_member_ix ON kasl.member_incident_recipient USING btree (member_id);


--
-- Name: member_keep_login_expires_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_keep_login_expires_ix ON kasl.member_keep_login USING btree (expires_at);


--
-- Name: member_keep_login_member_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_keep_login_member_ix ON kasl.member_keep_login USING btree (member_id);


--
-- Name: member_keep_login_session_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_keep_login_session_ix ON kasl.member_keep_login USING btree (session_id);


--
-- Name: member_login_ip_last_seen_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_login_ip_last_seen_ix ON kasl.member_login_ip USING btree (last_seen_at);


--
-- Name: member_scheduled_suspension_due_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_scheduled_suspension_due_ix ON kasl.member_scheduled_suspension USING btree (starts_at) WHERE (ended_at IS NULL);


--
-- Name: member_scheduled_suspension_member_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_scheduled_suspension_member_ix ON kasl.member_scheduled_suspension USING btree (member_id);


--
-- Name: member_session_activity_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_session_activity_ix ON kasl.member_session USING btree (last_activity_at);


--
-- Name: member_session_member_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_session_member_ix ON kasl.member_session USING btree (member_id);


--
-- Name: member_status_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_status_ix ON kasl.member USING btree (status, status_changed_at);


--
-- Name: member_token_member_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_token_member_ix ON kasl.member_token USING btree (member_id, kind);


--
-- Name: member_upload_member_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX member_upload_member_ix ON kasl.member_upload USING btree (member_id);


--
-- Name: policy_document_current_uq; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE UNIQUE INDEX policy_document_current_uq ON kasl.policy_document USING btree (kind) WHERE (status = 'CURRENT'::text);


--
-- Name: policy_document_pending_uq; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE UNIQUE INDEX policy_document_pending_uq ON kasl.policy_document USING btree (kind) WHERE (status = ANY (ARRAY['DRAFT'::text, 'SCHEDULED'::text]));


--
-- Name: popup_zone_item_public_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX popup_zone_item_public_ix ON kasl.popup_zone_item USING btree (locale, placement, sort_order, id) WHERE (deleted_at IS NULL);


--
-- Name: privacy_incident_closed_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_incident_closed_ix ON kasl.privacy_incident USING btree (closed_at) WHERE (closed_at IS NOT NULL);


--
-- Name: privacy_incident_form_recipient_submission_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_incident_form_recipient_submission_ix ON kasl.privacy_incident_form_recipient USING btree (submission_id);


--
-- Name: privacy_incident_known_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_incident_known_ix ON kasl.privacy_incident USING btree (known_at DESC, id DESC);


--
-- Name: privacy_incident_notice_incident_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_incident_notice_incident_ix ON kasl.privacy_incident_notice USING btree (incident_id, sent_at);


--
-- Name: privacy_provision_hold_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_provision_hold_ix ON kasl.privacy_provision USING btree (hold_id) WHERE (hold_id IS NOT NULL);


--
-- Name: privacy_provision_list_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_provision_list_ix ON kasl.privacy_provision USING btree (created_at DESC, id DESC);


--
-- Name: privacy_provision_recipient_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_provision_recipient_ix ON kasl.privacy_provision USING btree (recipient_id) WHERE (recipient_id IS NOT NULL);


--
-- Name: privacy_provision_scope_provision_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_provision_scope_provision_ix ON kasl.privacy_provision_scope USING btree (provision_id, "position");


--
-- Name: privacy_provision_subject_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_provision_subject_ix ON kasl.privacy_provision_subject USING btree (subject_type, subject_id);


--
-- Name: privacy_recipient_list_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_recipient_list_ix ON kasl.privacy_recipient USING btree (ended_on DESC, id DESC);


--
-- Name: privacy_request_closed_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_request_closed_ix ON kasl.privacy_request USING btree (closed_at) WHERE (closed_at IS NOT NULL);


--
-- Name: privacy_request_hold_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_request_hold_ix ON kasl.privacy_request USING btree (hold_id) WHERE (hold_id IS NOT NULL);


--
-- Name: privacy_request_open_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_request_open_ix ON kasl.privacy_request USING btree (due_on) WHERE (closed_at IS NULL);


--
-- Name: privacy_request_received_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_request_received_ix ON kasl.privacy_request USING btree (received_on DESC, id DESC);


--
-- Name: privacy_request_subject_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_request_subject_ix ON kasl.privacy_request USING btree (subject_ref) WHERE (subject_ref IS NOT NULL);


--
-- Name: privacy_request_subject_type_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX privacy_request_subject_type_ix ON kasl.privacy_request_subject USING btree (subject_type, subject_id);


--
-- Name: redirect_new_path_idx; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX redirect_new_path_idx ON kasl.redirect USING btree (new_path);


--
-- Name: report_contact_retain_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX report_contact_retain_ix ON kasl.report_contact USING btree (retain_until);


--
-- Name: report_legal_request_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX report_legal_request_ix ON kasl.report USING btree (legal_request_id);


--
-- Name: report_reporter_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX report_reporter_ix ON kasl.report USING btree (reporter_member_id);


--
-- Name: report_status_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX report_status_ix ON kasl.report USING btree (status, created_at DESC);


--
-- Name: report_target_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX report_target_ix ON kasl.report USING btree (target_type, target_id);


--
-- Name: retention_hold_target_ix; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX retention_hold_target_ix ON kasl.retention_hold USING btree (target_type, target_id);


--
-- Name: schema_history_ai_s_idx; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX schema_history_ai_s_idx ON kasl.schema_history_ai USING btree (success);


--
-- Name: schema_history_board_s_idx; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX schema_history_board_s_idx ON kasl.schema_history_board USING btree (success);


--
-- Name: schema_history_comment_member_s_idx; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX schema_history_comment_member_s_idx ON kasl.schema_history_comment_member USING btree (success);


--
-- Name: schema_history_comment_s_idx; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX schema_history_comment_s_idx ON kasl.schema_history_comment USING btree (success);


--
-- Name: schema_history_member_s_idx; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX schema_history_member_s_idx ON kasl.schema_history_member USING btree (success);


--
-- Name: schema_history_moderation_s_idx; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX schema_history_moderation_s_idx ON kasl.schema_history_moderation USING btree (success);


--
-- Name: schema_history_s_idx; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX schema_history_s_idx ON kasl.schema_history USING btree (success);


--
-- Name: spring_session_ix1; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE UNIQUE INDEX spring_session_ix1 ON kasl.spring_session USING btree (session_id);


--
-- Name: spring_session_ix2; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX spring_session_ix2 ON kasl.spring_session USING btree (expiry_time);


--
-- Name: spring_session_ix3; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE INDEX spring_session_ix3 ON kasl.spring_session USING btree (principal_name);


--
-- Name: work_hours_exemption_open_ux; Type: INDEX; Schema: kasl; Owner: migrator
--

CREATE UNIQUE INDEX work_hours_exemption_open_ux ON kasl.work_hours_exemption USING btree (admin_user_id) WHERE (ended_at IS NULL);


--
-- Name: access_review_reviewed_at_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX access_review_reviewed_at_ix ON kasl_audit.access_review USING btree (reviewed_at);


--
-- Name: account_review_reviewed_at_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX account_review_reviewed_at_ix ON kasl_audit.account_review USING btree (reviewed_at);


--
-- Name: audit_check_explanation_ux; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE UNIQUE INDEX audit_check_explanation_ux ON kasl_audit.audit_check USING btree (request_id) WHERE (kind = 'EXPLANATION'::text);


--
-- Name: audit_check_log_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX audit_check_log_ix ON kasl_audit.audit_check USING btree (audit_log_id, id);


--
-- Name: audit_check_recorded_at_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX audit_check_recorded_at_ix ON kasl_audit.audit_check USING btree (recorded_at);


--
-- Name: audit_check_subject_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX audit_check_subject_ix ON kasl_audit.audit_check USING btree (subject_admin_id) WHERE (kind = 'REQUEST'::text);


--
-- Name: audit_log_action_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX audit_log_action_ix ON kasl_audit.audit_log USING btree (action, occurred_at);


--
-- Name: audit_log_actor_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX audit_log_actor_ix ON kasl_audit.audit_log USING btree (actor_type, actor_id, occurred_at);


--
-- Name: audit_log_ip_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX audit_log_ip_ix ON kasl_audit.audit_log USING btree (ip, occurred_at) WHERE (ip IS NOT NULL);


--
-- Name: audit_log_occurred_at_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX audit_log_occurred_at_ix ON kasl_audit.audit_log USING btree (occurred_at);


--
-- Name: audit_log_seal_verify_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX audit_log_seal_verify_ix ON kasl_audit.audit_log USING btree (target_id, id) WHERE ((action = 'audit.seal.verify'::text) AND (target_type = 'audit-seal'::text));


--
-- Name: audit_log_subject_refs_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX audit_log_subject_refs_ix ON kasl_audit.audit_log USING gin (string_to_array(subject_ref, ','::text)) WHERE (subject_ref IS NOT NULL);


--
-- Name: audit_log_target_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX audit_log_target_ix ON kasl_audit.audit_log USING btree (target_type, target_id);


--
-- Name: audit_seal_to_id_ux; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE UNIQUE INDEX audit_seal_to_id_ux ON kasl_audit.audit_seal USING btree (to_id);


--
-- Name: dormant_account_keep_account_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX dormant_account_keep_account_ix ON kasl_audit.dormant_account_keep USING btree (admin_user_id, next_notice_at);


--
-- Name: plan_review_action_item_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX plan_review_action_item_ix ON kasl_audit.plan_review_action USING btree (plan_review_item_id, id);


--
-- Name: plan_review_reviewed_on_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX plan_review_reviewed_on_ix ON kasl_audit.plan_review USING btree (reviewed_on);


--
-- Name: privacy_training_trained_on_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX privacy_training_trained_on_ix ON kasl_audit.privacy_training USING btree (trained_on);


--
-- Name: usage_notice_noticed_on_ix; Type: INDEX; Schema: kasl_audit; Owner: migrator
--

CREATE INDEX usage_notice_noticed_on_ix ON kasl_audit.usage_notice USING btree (noticed_on);


--
-- Name: hold_snapshot_file_snapshot_idx; Type: INDEX; Schema: kasl_retained; Owner: migrator
--

CREATE INDEX hold_snapshot_file_snapshot_idx ON kasl_retained.hold_snapshot_file USING btree (snapshot_id);


--
-- Name: trade_record_expires_ix; Type: INDEX; Schema: kasl_retained; Owner: migrator
--

CREATE INDEX trade_record_expires_ix ON kasl_retained.trade_record USING btree (expires_on);


--
-- Name: trade_record_reference_ix; Type: INDEX; Schema: kasl_retained; Owner: migrator
--

CREATE INDEX trade_record_reference_ix ON kasl_retained.trade_record USING btree (source_key, reference);


--
-- Name: example_post_public_ix; Type: INDEX; Schema: site; Owner: migrator
--

CREATE INDEX example_post_public_ix ON site.example_post USING btree (locale, published_at DESC, id DESC) WHERE ((status = 'PUBLISHED'::text) AND (deleted_at IS NULL));


--
-- Name: example_post_scheduled_ix; Type: INDEX; Schema: site; Owner: migrator
--

CREATE INDEX example_post_scheduled_ix ON site.example_post USING btree (scheduled_at) WHERE (status = 'SCHEDULED'::text);


--
-- Name: example_post_translation_ix; Type: INDEX; Schema: site; Owner: migrator
--

CREATE INDEX example_post_translation_ix ON site.example_post USING btree (translation_group_id) WHERE (translation_group_id IS NOT NULL);


--
-- Name: member_post_list_ix; Type: INDEX; Schema: site; Owner: migrator
--

CREATE INDEX member_post_list_ix ON site.member_post USING btree (id DESC) WHERE (NOT hidden);


--
-- Name: member_post_member_ix; Type: INDEX; Schema: site; Owner: migrator
--

CREATE INDEX member_post_member_ix ON site.member_post USING btree (member_id);


--
-- Name: sample_order_completed_ix; Type: INDEX; Schema: site; Owner: migrator
--

CREATE INDEX sample_order_completed_ix ON site.sample_order USING btree (completed_at);


--
-- Name: sample_order_member_ix; Type: INDEX; Schema: site; Owner: migrator
--

CREATE INDEX sample_order_member_ix ON site.sample_order USING btree (member_id);


--
-- Name: schema_history_example_ordered_s_idx; Type: INDEX; Schema: site; Owner: migrator
--

CREATE INDEX schema_history_example_ordered_s_idx ON site.schema_history_example_ordered USING btree (success);


--
-- Name: schema_history_example_page_s_idx; Type: INDEX; Schema: site; Owner: migrator
--

CREATE INDEX schema_history_example_page_s_idx ON site.schema_history_example_page USING btree (success);


--
-- Name: schema_history_example_post_s_idx; Type: INDEX; Schema: site; Owner: migrator
--

CREATE INDEX schema_history_example_post_s_idx ON site.schema_history_example_post USING btree (success);


--
-- Name: schema_history_member_post_s_idx; Type: INDEX; Schema: site; Owner: migrator
--

CREATE INDEX schema_history_member_post_s_idx ON site.schema_history_member_post USING btree (success);


--
-- Name: schema_history_sample_order_s_idx; Type: INDEX; Schema: site; Owner: migrator
--

CREATE INDEX schema_history_sample_order_s_idx ON site.schema_history_sample_order USING btree (success);


--
-- Name: board_post board_post_fill_text_tr; Type: TRIGGER; Schema: kasl; Owner: migrator
--

CREATE TRIGGER board_post_fill_text_tr BEFORE INSERT OR UPDATE ON kasl.board_post FOR EACH ROW EXECUTE FUNCTION kasl.board_post_fill_text();


--
-- Name: admin_credential admin_credential_user_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_credential
    ADD CONSTRAINT admin_credential_user_fk FOREIGN KEY (admin_user_id) REFERENCES kasl.admin_user(id) ON DELETE CASCADE;


--
-- Name: admin_login_ip admin_login_ip_user_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_login_ip
    ADD CONSTRAINT admin_login_ip_user_fk FOREIGN KEY (admin_user_id) REFERENCES kasl.admin_user(id) ON DELETE CASCADE;


--
-- Name: admin_recovery_code admin_recovery_code_user_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_recovery_code
    ADD CONSTRAINT admin_recovery_code_user_fk FOREIGN KEY (admin_user_id) REFERENCES kasl.admin_user(id) ON DELETE CASCADE;


--
-- Name: admin_role_permission admin_role_permission_role_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_role_permission
    ADD CONSTRAINT admin_role_permission_role_fk FOREIGN KEY (admin_role_id) REFERENCES kasl.admin_role(id) ON DELETE CASCADE;


--
-- Name: admin_token admin_token_recovery_code_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_token
    ADD CONSTRAINT admin_token_recovery_code_fk FOREIGN KEY (recovery_code_id) REFERENCES kasl.admin_recovery_code(id) ON DELETE SET NULL;


--
-- Name: admin_token admin_token_user_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_token
    ADD CONSTRAINT admin_token_user_fk FOREIGN KEY (admin_user_id) REFERENCES kasl.admin_user(id) ON DELETE CASCADE;


--
-- Name: admin_user admin_user_role_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.admin_user
    ADD CONSTRAINT admin_user_role_fk FOREIGN KEY (admin_role_id) REFERENCES kasl.admin_role(id);


--
-- Name: board_category board_category_board_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.board_category
    ADD CONSTRAINT board_category_board_id_fkey FOREIGN KEY (board_id) REFERENCES kasl.board(id) ON DELETE CASCADE;


--
-- Name: board_category_name board_category_name_category_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.board_category_name
    ADD CONSTRAINT board_category_name_category_id_fkey FOREIGN KEY (category_id) REFERENCES kasl.board_category(id) ON DELETE CASCADE;


--
-- Name: board_description board_description_board_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.board_description
    ADD CONSTRAINT board_description_board_id_fkey FOREIGN KEY (board_id) REFERENCES kasl.board(id) ON DELETE CASCADE;


--
-- Name: board_post board_post_board_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.board_post
    ADD CONSTRAINT board_post_board_id_fkey FOREIGN KEY (board_id) REFERENCES kasl.board(id);


--
-- Name: board_post board_post_category_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.board_post
    ADD CONSTRAINT board_post_category_id_fkey FOREIGN KEY (category_id) REFERENCES kasl.board_category(id) ON DELETE SET NULL;


--
-- Name: comment_delete_token comment_delete_token_comment_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_delete_token
    ADD CONSTRAINT comment_delete_token_comment_id_fkey FOREIGN KEY (comment_id) REFERENCES kasl.comment(id) ON DELETE CASCADE;


--
-- Name: comment_incident_recipient comment_incident_recipient_comment_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_incident_recipient
    ADD CONSTRAINT comment_incident_recipient_comment_id_fkey FOREIGN KEY (comment_id) REFERENCES kasl.comment(id) ON DELETE CASCADE;


--
-- Name: comment_incident_recipient comment_incident_recipient_notice_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_incident_recipient
    ADD CONSTRAINT comment_incident_recipient_notice_id_fkey FOREIGN KEY (notice_id) REFERENCES kasl.privacy_incident_notice(id) ON DELETE CASCADE;


--
-- Name: comment_member_author comment_member_author_comment_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_member_author
    ADD CONSTRAINT comment_member_author_comment_id_fkey FOREIGN KEY (comment_id) REFERENCES kasl.comment(id) ON DELETE CASCADE;


--
-- Name: comment_member_author comment_member_author_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_member_author
    ADD CONSTRAINT comment_member_author_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: comment_member_setting comment_member_setting_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_member_setting
    ADD CONSTRAINT comment_member_setting_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: comment_notice_item comment_notice_item_comment_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_notice_item
    ADD CONSTRAINT comment_notice_item_comment_id_fkey FOREIGN KEY (comment_id) REFERENCES kasl.comment(id) ON DELETE CASCADE;


--
-- Name: comment_notice_item comment_notice_item_notice_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_notice_item
    ADD CONSTRAINT comment_notice_item_notice_id_fkey FOREIGN KEY (notice_id) REFERENCES kasl.comment_notice(id) ON DELETE CASCADE;


--
-- Name: comment_notice comment_notice_parent_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_notice
    ADD CONSTRAINT comment_notice_parent_id_fkey FOREIGN KEY (parent_id) REFERENCES kasl.comment(id) ON DELETE CASCADE;


--
-- Name: comment_notice comment_notice_thread_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment_notice
    ADD CONSTRAINT comment_notice_thread_id_fkey FOREIGN KEY (thread_id) REFERENCES kasl.comment_thread(id) ON DELETE CASCADE;


--
-- Name: comment comment_parent_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment
    ADD CONSTRAINT comment_parent_fk FOREIGN KEY (parent_id, parent_depth) REFERENCES kasl.comment(id, depth) ON DELETE CASCADE;


--
-- Name: comment comment_thread_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.comment
    ADD CONSTRAINT comment_thread_id_fkey FOREIGN KEY (thread_id) REFERENCES kasl.comment_thread(id) ON DELETE CASCADE;


--
-- Name: exposure_finding_item exposure_finding_item_finding_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.exposure_finding_item
    ADD CONSTRAINT exposure_finding_item_finding_id_fkey FOREIGN KEY (finding_id) REFERENCES kasl.exposure_finding(id) ON DELETE CASCADE;


--
-- Name: file_link file_link_file_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_link
    ADD CONSTRAINT file_link_file_fk FOREIGN KEY (file_id) REFERENCES kasl.file(id);


--
-- Name: file_og_job file_og_job_file_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_og_job
    ADD CONSTRAINT file_og_job_file_fk FOREIGN KEY (file_id) REFERENCES kasl.file(id) ON DELETE CASCADE;


--
-- Name: file_variant file_variant_file_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_variant
    ADD CONSTRAINT file_variant_file_fk FOREIGN KEY (file_id) REFERENCES kasl.file(id) ON DELETE CASCADE;


--
-- Name: file_vault file_vault_file_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.file_vault
    ADD CONSTRAINT file_vault_file_id_fkey FOREIGN KEY (file_id) REFERENCES kasl.file(id) ON DELETE SET NULL;


--
-- Name: form_reply_token form_reply_token_submission_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.form_reply_token
    ADD CONSTRAINT form_reply_token_submission_id_fkey FOREIGN KEY (submission_id) REFERENCES kasl.form_submission(id) ON DELETE CASCADE;


--
-- Name: internal_plan_omission internal_plan_omission_recorded_by_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.internal_plan_omission
    ADD CONSTRAINT internal_plan_omission_recorded_by_fkey FOREIGN KEY (recorded_by) REFERENCES kasl.admin_user(id) ON DELETE SET NULL;


--
-- Name: CONSTRAINT internal_plan_omission_recorded_by_fkey ON internal_plan_omission; Type: COMMENT; Schema: kasl; Owner: migrator
--

COMMENT ON CONSTRAINT internal_plan_omission_recorded_by_fkey ON kasl.internal_plan_omission IS 'kasl:no-index 사이트에 한 행뿐이다';


--
-- Name: internal_plan_read internal_plan_read_user_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.internal_plan_read
    ADD CONSTRAINT internal_plan_read_user_fk FOREIGN KEY (admin_user_id) REFERENCES kasl.admin_user(id) ON DELETE CASCADE;


--
-- Name: launch_step_deferral launch_step_deferral_deferred_by_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.launch_step_deferral
    ADD CONSTRAINT launch_step_deferral_deferred_by_fkey FOREIGN KEY (deferred_by) REFERENCES kasl.admin_user(id) ON DELETE SET NULL;


--
-- Name: CONSTRAINT launch_step_deferral_deferred_by_fkey ON launch_step_deferral; Type: COMMENT; Schema: kasl; Owner: migrator
--

COMMENT ON CONSTRAINT launch_step_deferral_deferred_by_fkey ON kasl.launch_step_deferral IS 'kasl:no-index 단계마다 한 행이라 스무 행 안팎에서 늘지 않는다';


--
-- Name: legal_request_contact legal_request_contact_request_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.legal_request_contact
    ADD CONSTRAINT legal_request_contact_request_id_fkey FOREIGN KEY (request_id) REFERENCES kasl.legal_request(id) ON DELETE CASCADE;


--
-- Name: legal_request_event legal_request_event_request_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.legal_request_event
    ADD CONSTRAINT legal_request_event_request_id_fkey FOREIGN KEY (request_id) REFERENCES kasl.legal_request(id) ON DELETE CASCADE;


--
-- Name: legal_request_file legal_request_file_request_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.legal_request_file
    ADD CONSTRAINT legal_request_file_request_id_fkey FOREIGN KEY (request_id) REFERENCES kasl.legal_request(id) ON DELETE CASCADE;


--
-- Name: legal_request_file legal_request_file_vault_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.legal_request_file
    ADD CONSTRAINT legal_request_file_vault_id_fkey FOREIGN KEY (vault_id) REFERENCES kasl.file_vault(id) ON DELETE CASCADE;


--
-- Name: legal_request_target legal_request_target_author_member_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.legal_request_target
    ADD CONSTRAINT legal_request_target_author_member_fk FOREIGN KEY (author_member_id) REFERENCES kasl.member(id) ON DELETE SET NULL;


--
-- Name: legal_request_target legal_request_target_report_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.legal_request_target
    ADD CONSTRAINT legal_request_target_report_id_fkey FOREIGN KEY (report_id) REFERENCES kasl.report(id) ON DELETE SET NULL;


--
-- Name: legal_request_target legal_request_target_request_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.legal_request_target
    ADD CONSTRAINT legal_request_target_request_id_fkey FOREIGN KEY (request_id) REFERENCES kasl.legal_request(id) ON DELETE CASCADE;


--
-- Name: mail_outbox mail_outbox_batch_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.mail_outbox
    ADD CONSTRAINT mail_outbox_batch_id_fkey FOREIGN KEY (batch_id) REFERENCES kasl.mail_batch(id) ON DELETE SET NULL;


--
-- Name: maintenance_preview_link maintenance_preview_link_round_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.maintenance_preview_link
    ADD CONSTRAINT maintenance_preview_link_round_fkey FOREIGN KEY (round) REFERENCES kasl.maintenance_preview_round(round) ON DELETE CASCADE;


--
-- Name: member_consent member_consent_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_consent
    ADD CONSTRAINT member_consent_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_credential member_credential_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_credential
    ADD CONSTRAINT member_credential_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_email_code member_email_code_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_email_code
    ADD CONSTRAINT member_email_code_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_guardian member_guardian_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_guardian
    ADD CONSTRAINT member_guardian_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_identity member_identity_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_identity
    ADD CONSTRAINT member_identity_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_incident_recipient member_incident_recipient_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_incident_recipient
    ADD CONSTRAINT member_incident_recipient_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_incident_recipient member_incident_recipient_notice_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_incident_recipient
    ADD CONSTRAINT member_incident_recipient_notice_id_fkey FOREIGN KEY (notice_id) REFERENCES kasl.privacy_incident_notice(id) ON DELETE CASCADE;


--
-- Name: member_keep_login member_keep_login_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_keep_login
    ADD CONSTRAINT member_keep_login_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_login_ip member_login_ip_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_login_ip
    ADD CONSTRAINT member_login_ip_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_passkey_handle member_passkey_handle_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_passkey_handle
    ADD CONSTRAINT member_passkey_handle_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_reset_notice member_reset_notice_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_reset_notice
    ADD CONSTRAINT member_reset_notice_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_scheduled_suspension member_scheduled_suspension_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_scheduled_suspension
    ADD CONSTRAINT member_scheduled_suspension_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_session member_session_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_session
    ADD CONSTRAINT member_session_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_social member_social_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_social
    ADD CONSTRAINT member_social_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_terms_history member_terms_history_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_terms_history
    ADD CONSTRAINT member_terms_history_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_token member_token_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_token
    ADD CONSTRAINT member_token_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_upload member_upload_file_public_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_upload
    ADD CONSTRAINT member_upload_file_public_id_fkey FOREIGN KEY (file_public_id) REFERENCES kasl.file(public_id) ON DELETE CASCADE;


--
-- Name: member_upload member_upload_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_upload
    ADD CONSTRAINT member_upload_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: member_usage_notice_refusal member_usage_notice_refusal_member_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.member_usage_notice_refusal
    ADD CONSTRAINT member_usage_notice_refusal_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id) ON DELETE CASCADE;


--
-- Name: privacy_incident_form_recipient privacy_incident_form_recipient_notice_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_incident_form_recipient
    ADD CONSTRAINT privacy_incident_form_recipient_notice_id_fkey FOREIGN KEY (notice_id) REFERENCES kasl.privacy_incident_notice(id) ON DELETE CASCADE;


--
-- Name: privacy_incident_form_recipient privacy_incident_form_recipient_submission_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_incident_form_recipient
    ADD CONSTRAINT privacy_incident_form_recipient_submission_id_fkey FOREIGN KEY (submission_id) REFERENCES kasl.form_submission(id) ON DELETE CASCADE;


--
-- Name: privacy_incident_notice_draft privacy_incident_notice_draft_incident_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_incident_notice_draft
    ADD CONSTRAINT privacy_incident_notice_draft_incident_id_fkey FOREIGN KEY (incident_id) REFERENCES kasl.privacy_incident(id) ON DELETE CASCADE;


--
-- Name: privacy_incident_notice privacy_incident_notice_incident_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_incident_notice
    ADD CONSTRAINT privacy_incident_notice_incident_id_fkey FOREIGN KEY (incident_id) REFERENCES kasl.privacy_incident(id) ON DELETE CASCADE;


--
-- Name: privacy_incident_notice privacy_incident_notice_mail_batch_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_incident_notice
    ADD CONSTRAINT privacy_incident_notice_mail_batch_id_fkey FOREIGN KEY (mail_batch_id) REFERENCES kasl.mail_batch(id);


--
-- Name: privacy_provision privacy_provision_hold_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_provision
    ADD CONSTRAINT privacy_provision_hold_id_fkey FOREIGN KEY (hold_id) REFERENCES kasl.retention_hold(id) ON DELETE SET NULL;


--
-- Name: privacy_provision privacy_provision_recipient_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_provision
    ADD CONSTRAINT privacy_provision_recipient_id_fkey FOREIGN KEY (recipient_id) REFERENCES kasl.privacy_recipient(id) ON DELETE SET NULL;


--
-- Name: privacy_provision_scope privacy_provision_scope_provision_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_provision_scope
    ADD CONSTRAINT privacy_provision_scope_provision_id_fkey FOREIGN KEY (provision_id) REFERENCES kasl.privacy_provision(id) ON DELETE CASCADE;


--
-- Name: privacy_provision_subject privacy_provision_subject_scope_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_provision_subject
    ADD CONSTRAINT privacy_provision_subject_scope_id_fkey FOREIGN KEY (scope_id) REFERENCES kasl.privacy_provision_scope(id) ON DELETE CASCADE;


--
-- Name: privacy_recipient_revision privacy_recipient_revision_recipient_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_recipient_revision
    ADD CONSTRAINT privacy_recipient_revision_recipient_id_fkey FOREIGN KEY (recipient_id) REFERENCES kasl.privacy_recipient(id) ON DELETE CASCADE;


--
-- Name: privacy_request_content privacy_request_content_request_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_request_content
    ADD CONSTRAINT privacy_request_content_request_id_fkey FOREIGN KEY (request_id) REFERENCES kasl.privacy_request_withdrawn(request_id) ON DELETE CASCADE;


--
-- Name: privacy_request privacy_request_hold_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_request
    ADD CONSTRAINT privacy_request_hold_id_fkey FOREIGN KEY (hold_id) REFERENCES kasl.retention_hold(id) ON DELETE SET NULL;


--
-- Name: privacy_request_recipient_check privacy_request_recipient_check_request_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_request_recipient_check
    ADD CONSTRAINT privacy_request_recipient_check_request_id_fkey FOREIGN KEY (request_id) REFERENCES kasl.privacy_request(id) ON DELETE CASCADE;


--
-- Name: privacy_request_subject privacy_request_subject_request_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_request_subject
    ADD CONSTRAINT privacy_request_subject_request_id_fkey FOREIGN KEY (request_id) REFERENCES kasl.privacy_request(id) ON DELETE CASCADE;


--
-- Name: privacy_request_unlisted_check privacy_request_unlisted_check_request_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_request_unlisted_check
    ADD CONSTRAINT privacy_request_unlisted_check_request_id_fkey FOREIGN KEY (request_id) REFERENCES kasl.privacy_request(id) ON DELETE CASCADE;


--
-- Name: privacy_request_withdrawn privacy_request_withdrawn_request_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.privacy_request_withdrawn
    ADD CONSTRAINT privacy_request_withdrawn_request_id_fkey FOREIGN KEY (request_id) REFERENCES kasl.privacy_request(id) ON DELETE CASCADE;


--
-- Name: report_contact report_contact_report_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.report_contact
    ADD CONSTRAINT report_contact_report_id_fkey FOREIGN KEY (report_id) REFERENCES kasl.report(id) ON DELETE CASCADE;


--
-- Name: report report_legal_request_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.report
    ADD CONSTRAINT report_legal_request_fk FOREIGN KEY (legal_request_id) REFERENCES kasl.legal_request(id) ON DELETE SET NULL;


--
-- Name: report report_reporter_member_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.report
    ADD CONSTRAINT report_reporter_member_fk FOREIGN KEY (reporter_member_id) REFERENCES kasl.member(id) ON DELETE SET NULL;


--
-- Name: spring_session_attributes spring_session_attributes_fk; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.spring_session_attributes
    ADD CONSTRAINT spring_session_attributes_fk FOREIGN KEY (session_primary_id) REFERENCES kasl.spring_session(primary_id) ON DELETE CASCADE;


--
-- Name: work_hours_day work_hours_day_work_hours_id_fkey; Type: FK CONSTRAINT; Schema: kasl; Owner: migrator
--

ALTER TABLE ONLY kasl.work_hours_day
    ADD CONSTRAINT work_hours_day_work_hours_id_fkey FOREIGN KEY (work_hours_id) REFERENCES kasl.work_hours(id) ON DELETE CASCADE;


--
-- Name: account_review_item account_review_item_review_fk; Type: FK CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.account_review_item
    ADD CONSTRAINT account_review_item_review_fk FOREIGN KEY (account_review_id) REFERENCES kasl_audit.account_review(id);


--
-- Name: plan_review_action plan_review_action_item_fk; Type: FK CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.plan_review_action
    ADD CONSTRAINT plan_review_action_item_fk FOREIGN KEY (plan_review_item_id) REFERENCES kasl_audit.plan_review_item(id);


--
-- Name: plan_review_item plan_review_item_review_fk; Type: FK CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.plan_review_item
    ADD CONSTRAINT plan_review_item_review_fk FOREIGN KEY (plan_review_id) REFERENCES kasl_audit.plan_review(id);


--
-- Name: privacy_training_attendee privacy_training_attendee_training_fk; Type: FK CONSTRAINT; Schema: kasl_audit; Owner: migrator
--

ALTER TABLE ONLY kasl_audit.privacy_training_attendee
    ADD CONSTRAINT privacy_training_attendee_training_fk FOREIGN KEY (privacy_training_id) REFERENCES kasl_audit.privacy_training(id);


--
-- Name: hold_snapshot_file hold_snapshot_file_snapshot_id_fkey; Type: FK CONSTRAINT; Schema: kasl_retained; Owner: migrator
--

ALTER TABLE ONLY kasl_retained.hold_snapshot_file
    ADD CONSTRAINT hold_snapshot_file_snapshot_id_fkey FOREIGN KEY (snapshot_id) REFERENCES kasl_retained.hold_snapshot(id) ON DELETE CASCADE;


--
-- Name: hold_snapshot hold_snapshot_hold_id_fkey; Type: FK CONSTRAINT; Schema: kasl_retained; Owner: migrator
--

ALTER TABLE ONLY kasl_retained.hold_snapshot
    ADD CONSTRAINT hold_snapshot_hold_id_fkey FOREIGN KEY (hold_id) REFERENCES kasl.retention_hold(id);


--
-- Name: member_post member_post_member_id_fkey; Type: FK CONSTRAINT; Schema: site; Owner: migrator
--

ALTER TABLE ONLY site.member_post
    ADD CONSTRAINT member_post_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id);


--
-- Name: sample_order sample_order_member_id_fkey; Type: FK CONSTRAINT; Schema: site; Owner: migrator
--

ALTER TABLE ONLY site.sample_order
    ADD CONSTRAINT sample_order_member_id_fkey FOREIGN KEY (member_id) REFERENCES kasl.member(id);


--
-- Name: SCHEMA kasl; Type: ACL; Schema: -; Owner: migrator
--

GRANT USAGE ON SCHEMA kasl TO app;
GRANT USAGE ON SCHEMA kasl TO backup;
GRANT USAGE ON SCHEMA kasl TO ops;


--
-- Name: SCHEMA kasl_audit; Type: ACL; Schema: -; Owner: migrator
--

GRANT USAGE ON SCHEMA kasl_audit TO app;
GRANT USAGE ON SCHEMA kasl_audit TO backup;
GRANT USAGE ON SCHEMA kasl_audit TO ops;


--
-- Name: SCHEMA kasl_retained; Type: ACL; Schema: -; Owner: migrator
--

GRANT USAGE ON SCHEMA kasl_retained TO app;
GRANT USAGE ON SCHEMA kasl_retained TO backup;


--
-- Name: SCHEMA site; Type: ACL; Schema: -; Owner: migrator
--

GRANT USAGE ON SCHEMA site TO app;
GRANT USAGE ON SCHEMA site TO backup;
GRANT USAGE ON SCHEMA site TO ops;


--
-- Name: FUNCTION backup_exclude(target regclass); Type: ACL; Schema: kasl; Owner: migrator
--

REVOKE ALL ON FUNCTION kasl.backup_exclude(target regclass) FROM PUBLIC;


--
-- Name: FUNCTION board_post_fill_text(); Type: ACL; Schema: kasl; Owner: migrator
--

REVOKE ALL ON FUNCTION kasl.board_post_fill_text() FROM PUBLIC;
GRANT ALL ON FUNCTION kasl.board_post_fill_text() TO app;


--
-- Name: FUNCTION purge(p_retention interval); Type: ACL; Schema: kasl_audit; Owner: migrator
--

REVOKE ALL ON FUNCTION kasl_audit.purge(p_retention interval) FROM PUBLIC;
GRANT ALL ON FUNCTION kasl_audit.purge(p_retention interval) TO app;


--
-- Name: FUNCTION purge_review_records(p_kind text, p_retention interval); Type: ACL; Schema: kasl_audit; Owner: migrator
--

REVOKE ALL ON FUNCTION kasl_audit.purge_review_records(p_kind text, p_retention interval) FROM PUBLIC;
GRANT ALL ON FUNCTION kasl_audit.purge_review_records(p_kind text, p_retention interval) TO app;


--
-- Name: FUNCTION seal(p_lock_timeout_ms integer); Type: ACL; Schema: kasl_audit; Owner: migrator
--

REVOKE ALL ON FUNCTION kasl_audit.seal(p_lock_timeout_ms integer) FROM PUBLIC;
GRANT ALL ON FUNCTION kasl_audit.seal(p_lock_timeout_ms integer) TO app;


--
-- Name: FUNCTION seal_hash(p_from_id bigint, p_to_id bigint, p_format_version integer); Type: ACL; Schema: kasl_audit; Owner: migrator
--

REVOKE ALL ON FUNCTION kasl_audit.seal_hash(p_from_id bigint, p_to_id bigint, p_format_version integer) FROM PUBLIC;


--
-- Name: FUNCTION verify_seal(p_seq bigint); Type: ACL; Schema: kasl_audit; Owner: migrator
--

REVOKE ALL ON FUNCTION kasl_audit.verify_seal(p_seq bigint) FROM PUBLIC;
GRANT ALL ON FUNCTION kasl_audit.verify_seal(p_seq bigint) TO app;


--
-- Name: TABLE accessibility_mark; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.accessibility_mark TO app;
GRANT SELECT ON TABLE kasl.accessibility_mark TO backup;
GRANT SELECT ON TABLE kasl.accessibility_mark TO ops;


--
-- Name: SEQUENCE accessibility_mark_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.accessibility_mark_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.accessibility_mark_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.accessibility_mark_id_seq TO ops;


--
-- Name: TABLE admin_credential; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.admin_credential TO app;
GRANT SELECT ON TABLE kasl.admin_credential TO backup;
GRANT SELECT ON TABLE kasl.admin_credential TO ops;


--
-- Name: SEQUENCE admin_credential_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.admin_credential_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.admin_credential_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.admin_credential_id_seq TO ops;


--
-- Name: TABLE admin_login_ip; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.admin_login_ip TO app;
GRANT SELECT ON TABLE kasl.admin_login_ip TO backup;
GRANT SELECT ON TABLE kasl.admin_login_ip TO ops;


--
-- Name: TABLE admin_menu_super_admin_only; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.admin_menu_super_admin_only TO app;
GRANT SELECT ON TABLE kasl.admin_menu_super_admin_only TO backup;
GRANT SELECT ON TABLE kasl.admin_menu_super_admin_only TO ops;


--
-- Name: TABLE admin_recovery_code; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.admin_recovery_code TO app;
GRANT SELECT ON TABLE kasl.admin_recovery_code TO backup;
GRANT SELECT ON TABLE kasl.admin_recovery_code TO ops;


--
-- Name: SEQUENCE admin_recovery_code_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.admin_recovery_code_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.admin_recovery_code_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.admin_recovery_code_id_seq TO ops;


--
-- Name: TABLE admin_role; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.admin_role TO app;
GRANT SELECT ON TABLE kasl.admin_role TO backup;
GRANT SELECT ON TABLE kasl.admin_role TO ops;


--
-- Name: SEQUENCE admin_role_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.admin_role_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.admin_role_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.admin_role_id_seq TO ops;


--
-- Name: TABLE admin_role_permission; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.admin_role_permission TO app;
GRANT SELECT ON TABLE kasl.admin_role_permission TO backup;
GRANT SELECT ON TABLE kasl.admin_role_permission TO ops;


--
-- Name: SEQUENCE admin_role_permission_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.admin_role_permission_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.admin_role_permission_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.admin_role_permission_id_seq TO ops;


--
-- Name: TABLE admin_token; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.admin_token TO app;
GRANT SELECT ON TABLE kasl.admin_token TO backup;
GRANT SELECT ON TABLE kasl.admin_token TO ops;


--
-- Name: SEQUENCE admin_token_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.admin_token_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.admin_token_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.admin_token_id_seq TO ops;


--
-- Name: TABLE admin_user; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.admin_user TO app;
GRANT SELECT ON TABLE kasl.admin_user TO backup;
GRANT SELECT ON TABLE kasl.admin_user TO ops;


--
-- Name: SEQUENCE admin_user_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.admin_user_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.admin_user_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.admin_user_id_seq TO ops;


--
-- Name: TABLE ai_action_nonce; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.ai_action_nonce TO app;
GRANT SELECT ON TABLE kasl.ai_action_nonce TO backup;
GRANT SELECT ON TABLE kasl.ai_action_nonce TO ops;


--
-- Name: TABLE ai_assist; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.ai_assist TO app;
GRANT SELECT ON TABLE kasl.ai_assist TO backup;
GRANT SELECT ON TABLE kasl.ai_assist TO ops;


--
-- Name: TABLE ai_assistant_stat; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.ai_assistant_stat TO app;
GRANT SELECT ON TABLE kasl.ai_assistant_stat TO backup;
GRANT SELECT ON TABLE kasl.ai_assistant_stat TO ops;


--
-- Name: TABLE ai_usage; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.ai_usage TO app;
GRANT SELECT ON TABLE kasl.ai_usage TO backup;
GRANT SELECT ON TABLE kasl.ai_usage TO ops;


--
-- Name: SEQUENCE ai_usage_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.ai_usage_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.ai_usage_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.ai_usage_id_seq TO ops;


--
-- Name: TABLE app_start; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.app_start TO app;
GRANT SELECT ON TABLE kasl.app_start TO backup;
GRANT SELECT ON TABLE kasl.app_start TO ops;


--
-- Name: TABLE backup_exclusion; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT ON TABLE kasl.backup_exclusion TO app;
GRANT SELECT ON TABLE kasl.backup_exclusion TO backup;
GRANT SELECT ON TABLE kasl.backup_exclusion TO ops;


--
-- Name: TABLE board; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.board TO app;
GRANT SELECT ON TABLE kasl.board TO backup;
GRANT SELECT ON TABLE kasl.board TO ops;


--
-- Name: TABLE board_category; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.board_category TO app;
GRANT SELECT ON TABLE kasl.board_category TO backup;
GRANT SELECT ON TABLE kasl.board_category TO ops;


--
-- Name: SEQUENCE board_category_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.board_category_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.board_category_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.board_category_id_seq TO ops;


--
-- Name: TABLE board_category_name; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.board_category_name TO app;
GRANT SELECT ON TABLE kasl.board_category_name TO backup;
GRANT SELECT ON TABLE kasl.board_category_name TO ops;


--
-- Name: TABLE board_description; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.board_description TO app;
GRANT SELECT ON TABLE kasl.board_description TO backup;
GRANT SELECT ON TABLE kasl.board_description TO ops;


--
-- Name: SEQUENCE board_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.board_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.board_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.board_id_seq TO ops;


--
-- Name: TABLE board_post; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.board_post TO app;
GRANT SELECT ON TABLE kasl.board_post TO backup;
GRANT SELECT ON TABLE kasl.board_post TO ops;


--
-- Name: SEQUENCE board_post_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.board_post_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.board_post_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.board_post_id_seq TO ops;


--
-- Name: TABLE comment; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.comment TO app;
GRANT SELECT ON TABLE kasl.comment TO backup;
GRANT SELECT ON TABLE kasl.comment TO ops;


--
-- Name: TABLE comment_banned_word; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.comment_banned_word TO app;
GRANT SELECT ON TABLE kasl.comment_banned_word TO backup;
GRANT SELECT ON TABLE kasl.comment_banned_word TO ops;


--
-- Name: SEQUENCE comment_banned_word_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.comment_banned_word_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.comment_banned_word_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.comment_banned_word_id_seq TO ops;


--
-- Name: TABLE comment_block; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.comment_block TO app;
GRANT SELECT ON TABLE kasl.comment_block TO backup;
GRANT SELECT ON TABLE kasl.comment_block TO ops;


--
-- Name: SEQUENCE comment_block_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.comment_block_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.comment_block_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.comment_block_id_seq TO ops;


--
-- Name: TABLE comment_delete_token; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.comment_delete_token TO app;
GRANT SELECT ON TABLE kasl.comment_delete_token TO backup;
GRANT SELECT ON TABLE kasl.comment_delete_token TO ops;


--
-- Name: SEQUENCE comment_delete_token_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.comment_delete_token_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.comment_delete_token_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.comment_delete_token_id_seq TO ops;


--
-- Name: TABLE comment_email_code; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.comment_email_code TO app;
GRANT SELECT ON TABLE kasl.comment_email_code TO backup;
GRANT SELECT ON TABLE kasl.comment_email_code TO ops;


--
-- Name: SEQUENCE comment_email_code_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.comment_email_code_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.comment_email_code_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.comment_email_code_id_seq TO ops;


--
-- Name: SEQUENCE comment_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.comment_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.comment_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.comment_id_seq TO ops;


--
-- Name: TABLE comment_incident_recipient; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.comment_incident_recipient TO app;
GRANT SELECT ON TABLE kasl.comment_incident_recipient TO backup;
GRANT SELECT ON TABLE kasl.comment_incident_recipient TO ops;


--
-- Name: SEQUENCE comment_incident_recipient_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.comment_incident_recipient_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.comment_incident_recipient_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.comment_incident_recipient_id_seq TO ops;


--
-- Name: TABLE comment_member_author; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.comment_member_author TO app;
GRANT SELECT ON TABLE kasl.comment_member_author TO backup;
GRANT SELECT ON TABLE kasl.comment_member_author TO ops;


--
-- Name: TABLE comment_member_setting; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.comment_member_setting TO app;
GRANT SELECT ON TABLE kasl.comment_member_setting TO backup;
GRANT SELECT ON TABLE kasl.comment_member_setting TO ops;


--
-- Name: TABLE comment_notice; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.comment_notice TO app;
GRANT SELECT ON TABLE kasl.comment_notice TO backup;
GRANT SELECT ON TABLE kasl.comment_notice TO ops;


--
-- Name: SEQUENCE comment_notice_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.comment_notice_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.comment_notice_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.comment_notice_id_seq TO ops;


--
-- Name: TABLE comment_notice_item; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.comment_notice_item TO app;
GRANT SELECT ON TABLE kasl.comment_notice_item TO backup;
GRANT SELECT ON TABLE kasl.comment_notice_item TO ops;


--
-- Name: TABLE comment_target_setting; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.comment_target_setting TO app;
GRANT SELECT ON TABLE kasl.comment_target_setting TO backup;
GRANT SELECT ON TABLE kasl.comment_target_setting TO ops;


--
-- Name: TABLE comment_thread; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.comment_thread TO app;
GRANT SELECT ON TABLE kasl.comment_thread TO backup;
GRANT SELECT ON TABLE kasl.comment_thread TO ops;


--
-- Name: SEQUENCE comment_thread_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.comment_thread_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.comment_thread_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.comment_thread_id_seq TO ops;


--
-- Name: TABLE content_purge_hold; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.content_purge_hold TO app;
GRANT SELECT ON TABLE kasl.content_purge_hold TO backup;
GRANT SELECT ON TABLE kasl.content_purge_hold TO ops;


--
-- Name: TABLE content_tag; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.content_tag TO app;
GRANT SELECT ON TABLE kasl.content_tag TO backup;
GRANT SELECT ON TABLE kasl.content_tag TO ops;


--
-- Name: TABLE exposure_allow_value; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.exposure_allow_value TO app;
GRANT SELECT ON TABLE kasl.exposure_allow_value TO backup;
GRANT SELECT ON TABLE kasl.exposure_allow_value TO ops;


--
-- Name: SEQUENCE exposure_allow_value_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.exposure_allow_value_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.exposure_allow_value_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.exposure_allow_value_id_seq TO ops;


--
-- Name: TABLE exposure_finding; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.exposure_finding TO app;
GRANT SELECT ON TABLE kasl.exposure_finding TO backup;
GRANT SELECT ON TABLE kasl.exposure_finding TO ops;


--
-- Name: SEQUENCE exposure_finding_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.exposure_finding_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.exposure_finding_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.exposure_finding_id_seq TO ops;


--
-- Name: TABLE exposure_finding_item; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.exposure_finding_item TO app;
GRANT SELECT ON TABLE kasl.exposure_finding_item TO backup;
GRANT SELECT ON TABLE kasl.exposure_finding_item TO ops;


--
-- Name: TABLE exposure_scan_cursor; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.exposure_scan_cursor TO app;
GRANT SELECT ON TABLE kasl.exposure_scan_cursor TO backup;
GRANT SELECT ON TABLE kasl.exposure_scan_cursor TO ops;


--
-- Name: TABLE file; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.file TO app;
GRANT SELECT ON TABLE kasl.file TO backup;
GRANT SELECT ON TABLE kasl.file TO ops;


--
-- Name: SEQUENCE file_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.file_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.file_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.file_id_seq TO ops;


--
-- Name: TABLE file_link; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.file_link TO app;
GRANT SELECT ON TABLE kasl.file_link TO backup;
GRANT SELECT ON TABLE kasl.file_link TO ops;


--
-- Name: SEQUENCE file_link_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.file_link_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.file_link_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.file_link_id_seq TO ops;


--
-- Name: TABLE file_og_job; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.file_og_job TO app;
GRANT SELECT ON TABLE kasl.file_og_job TO backup;
GRANT SELECT ON TABLE kasl.file_og_job TO ops;


--
-- Name: SEQUENCE file_og_job_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.file_og_job_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.file_og_job_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.file_og_job_id_seq TO ops;


--
-- Name: TABLE file_owner; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.file_owner TO app;
GRANT SELECT ON TABLE kasl.file_owner TO backup;
GRANT SELECT ON TABLE kasl.file_owner TO ops;


--
-- Name: TABLE file_purge_job; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.file_purge_job TO app;
GRANT SELECT ON TABLE kasl.file_purge_job TO backup;
GRANT SELECT ON TABLE kasl.file_purge_job TO ops;


--
-- Name: SEQUENCE file_purge_job_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.file_purge_job_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.file_purge_job_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.file_purge_job_id_seq TO ops;


--
-- Name: TABLE file_upload_block_alert; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.file_upload_block_alert TO app;
GRANT SELECT ON TABLE kasl.file_upload_block_alert TO backup;
GRANT SELECT ON TABLE kasl.file_upload_block_alert TO ops;


--
-- Name: SEQUENCE file_upload_block_alert_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.file_upload_block_alert_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.file_upload_block_alert_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.file_upload_block_alert_id_seq TO ops;


--
-- Name: TABLE file_variant; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.file_variant TO app;
GRANT SELECT ON TABLE kasl.file_variant TO backup;
GRANT SELECT ON TABLE kasl.file_variant TO ops;


--
-- Name: SEQUENCE file_variant_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.file_variant_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.file_variant_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.file_variant_id_seq TO ops;


--
-- Name: TABLE file_vault; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.file_vault TO app;
GRANT SELECT ON TABLE kasl.file_vault TO backup;
GRANT SELECT ON TABLE kasl.file_vault TO ops;


--
-- Name: SEQUENCE file_vault_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.file_vault_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.file_vault_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.file_vault_id_seq TO ops;


--
-- Name: TABLE form_reply_token; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.form_reply_token TO app;
GRANT SELECT ON TABLE kasl.form_reply_token TO backup;
GRANT SELECT ON TABLE kasl.form_reply_token TO ops;


--
-- Name: SEQUENCE form_reply_token_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.form_reply_token_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.form_reply_token_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.form_reply_token_id_seq TO ops;


--
-- Name: TABLE form_submission; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.form_submission TO app;
GRANT SELECT ON TABLE kasl.form_submission TO backup;
GRANT SELECT ON TABLE kasl.form_submission TO ops;


--
-- Name: SEQUENCE form_submission_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.form_submission_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.form_submission_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.form_submission_id_seq TO ops;


--
-- Name: TABLE host_job_missing; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.host_job_missing TO app;
GRANT SELECT ON TABLE kasl.host_job_missing TO backup;
GRANT SELECT ON TABLE kasl.host_job_missing TO ops;


--
-- Name: TABLE image_slot_state; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.image_slot_state TO app;
GRANT SELECT ON TABLE kasl.image_slot_state TO backup;
GRANT SELECT ON TABLE kasl.image_slot_state TO ops;


--
-- Name: TABLE internal_plan_omission; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.internal_plan_omission TO app;
GRANT SELECT ON TABLE kasl.internal_plan_omission TO backup;
GRANT SELECT ON TABLE kasl.internal_plan_omission TO ops;


--
-- Name: TABLE internal_plan_read; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.internal_plan_read TO app;
GRANT SELECT ON TABLE kasl.internal_plan_read TO backup;
GRANT SELECT ON TABLE kasl.internal_plan_read TO ops;


--
-- Name: TABLE ip_access_rule; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.ip_access_rule TO app;
GRANT SELECT ON TABLE kasl.ip_access_rule TO backup;
GRANT SELECT ON TABLE kasl.ip_access_rule TO ops;


--
-- Name: SEQUENCE ip_access_rule_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.ip_access_rule_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.ip_access_rule_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.ip_access_rule_id_seq TO ops;


--
-- Name: TABLE launch_step_deferral; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.launch_step_deferral TO app;
GRANT SELECT ON TABLE kasl.launch_step_deferral TO backup;
GRANT SELECT ON TABLE kasl.launch_step_deferral TO ops;


--
-- Name: TABLE legal_profile_applied; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.legal_profile_applied TO app;
GRANT SELECT ON TABLE kasl.legal_profile_applied TO backup;
GRANT SELECT ON TABLE kasl.legal_profile_applied TO ops;


--
-- Name: SEQUENCE legal_profile_applied_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.legal_profile_applied_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.legal_profile_applied_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.legal_profile_applied_id_seq TO ops;


--
-- Name: TABLE legal_request; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.legal_request TO app;
GRANT SELECT ON TABLE kasl.legal_request TO backup;
GRANT SELECT ON TABLE kasl.legal_request TO ops;


--
-- Name: TABLE legal_request_contact; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.legal_request_contact TO app;
GRANT SELECT ON TABLE kasl.legal_request_contact TO backup;
GRANT SELECT ON TABLE kasl.legal_request_contact TO ops;


--
-- Name: TABLE legal_request_event; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.legal_request_event TO app;
GRANT SELECT ON TABLE kasl.legal_request_event TO backup;
GRANT SELECT ON TABLE kasl.legal_request_event TO ops;


--
-- Name: SEQUENCE legal_request_event_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.legal_request_event_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.legal_request_event_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.legal_request_event_id_seq TO ops;


--
-- Name: TABLE legal_request_file; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.legal_request_file TO app;
GRANT SELECT ON TABLE kasl.legal_request_file TO backup;
GRANT SELECT ON TABLE kasl.legal_request_file TO ops;


--
-- Name: SEQUENCE legal_request_file_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.legal_request_file_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.legal_request_file_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.legal_request_file_id_seq TO ops;


--
-- Name: SEQUENCE legal_request_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.legal_request_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.legal_request_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.legal_request_id_seq TO ops;


--
-- Name: SEQUENCE legal_request_intake_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.legal_request_intake_seq TO app;
GRANT SELECT ON SEQUENCE kasl.legal_request_intake_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.legal_request_intake_seq TO ops;


--
-- Name: TABLE legal_request_target; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.legal_request_target TO app;
GRANT SELECT ON TABLE kasl.legal_request_target TO backup;
GRANT SELECT ON TABLE kasl.legal_request_target TO ops;


--
-- Name: SEQUENCE legal_request_target_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.legal_request_target_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.legal_request_target_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.legal_request_target_id_seq TO ops;


--
-- Name: TABLE mail_batch; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.mail_batch TO app;
GRANT SELECT ON TABLE kasl.mail_batch TO backup;
GRANT SELECT ON TABLE kasl.mail_batch TO ops;


--
-- Name: SEQUENCE mail_batch_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.mail_batch_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.mail_batch_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.mail_batch_id_seq TO ops;


--
-- Name: TABLE mail_health; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.mail_health TO app;
GRANT SELECT ON TABLE kasl.mail_health TO backup;
GRANT SELECT ON TABLE kasl.mail_health TO ops;


--
-- Name: TABLE mail_outbox; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.mail_outbox TO app;
GRANT SELECT ON TABLE kasl.mail_outbox TO backup;
GRANT SELECT ON TABLE kasl.mail_outbox TO ops;


--
-- Name: SEQUENCE mail_outbox_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.mail_outbox_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.mail_outbox_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.mail_outbox_id_seq TO ops;


--
-- Name: TABLE maintenance_preview_link; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.maintenance_preview_link TO app;
GRANT SELECT ON TABLE kasl.maintenance_preview_link TO backup;
GRANT SELECT ON TABLE kasl.maintenance_preview_link TO ops;


--
-- Name: SEQUENCE maintenance_preview_link_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.maintenance_preview_link_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.maintenance_preview_link_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.maintenance_preview_link_id_seq TO ops;


--
-- Name: TABLE maintenance_preview_round; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.maintenance_preview_round TO app;
GRANT SELECT ON TABLE kasl.maintenance_preview_round TO backup;
GRANT SELECT ON TABLE kasl.maintenance_preview_round TO ops;


--
-- Name: TABLE maintenance_schedule; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.maintenance_schedule TO app;
GRANT SELECT ON TABLE kasl.maintenance_schedule TO backup;
GRANT SELECT ON TABLE kasl.maintenance_schedule TO ops;


--
-- Name: SEQUENCE maintenance_schedule_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.maintenance_schedule_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.maintenance_schedule_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.maintenance_schedule_id_seq TO ops;


--
-- Name: TABLE member; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member TO app;
GRANT SELECT ON TABLE kasl.member TO backup;
GRANT SELECT ON TABLE kasl.member TO ops;


--
-- Name: TABLE member_consent; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_consent TO app;
GRANT SELECT ON TABLE kasl.member_consent TO backup;
GRANT SELECT ON TABLE kasl.member_consent TO ops;


--
-- Name: SEQUENCE member_consent_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.member_consent_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.member_consent_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.member_consent_id_seq TO ops;


--
-- Name: TABLE member_credential; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_credential TO app;
GRANT SELECT ON TABLE kasl.member_credential TO backup;
GRANT SELECT ON TABLE kasl.member_credential TO ops;


--
-- Name: SEQUENCE member_credential_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.member_credential_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.member_credential_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.member_credential_id_seq TO ops;


--
-- Name: TABLE member_email_code; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_email_code TO app;
GRANT SELECT ON TABLE kasl.member_email_code TO backup;
GRANT SELECT ON TABLE kasl.member_email_code TO ops;


--
-- Name: SEQUENCE member_email_code_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.member_email_code_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.member_email_code_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.member_email_code_id_seq TO ops;


--
-- Name: TABLE member_guardian; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_guardian TO app;
GRANT SELECT ON TABLE kasl.member_guardian TO backup;
GRANT SELECT ON TABLE kasl.member_guardian TO ops;


--
-- Name: SEQUENCE member_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.member_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.member_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.member_id_seq TO ops;


--
-- Name: TABLE member_identity; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_identity TO app;
GRANT SELECT ON TABLE kasl.member_identity TO backup;
GRANT SELECT ON TABLE kasl.member_identity TO ops;


--
-- Name: TABLE member_incident_recipient; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_incident_recipient TO app;
GRANT SELECT ON TABLE kasl.member_incident_recipient TO backup;
GRANT SELECT ON TABLE kasl.member_incident_recipient TO ops;


--
-- Name: SEQUENCE member_incident_recipient_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.member_incident_recipient_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.member_incident_recipient_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.member_incident_recipient_id_seq TO ops;


--
-- Name: TABLE member_invite; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_invite TO app;
GRANT SELECT ON TABLE kasl.member_invite TO backup;
GRANT SELECT ON TABLE kasl.member_invite TO ops;


--
-- Name: SEQUENCE member_invite_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.member_invite_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.member_invite_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.member_invite_id_seq TO ops;


--
-- Name: TABLE member_job_state; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_job_state TO app;
GRANT SELECT ON TABLE kasl.member_job_state TO backup;
GRANT SELECT ON TABLE kasl.member_job_state TO ops;


--
-- Name: SEQUENCE member_job_state_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.member_job_state_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.member_job_state_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.member_job_state_id_seq TO ops;


--
-- Name: TABLE member_keep_login; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_keep_login TO app;
GRANT SELECT ON TABLE kasl.member_keep_login TO backup;
GRANT SELECT ON TABLE kasl.member_keep_login TO ops;


--
-- Name: SEQUENCE member_keep_login_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.member_keep_login_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.member_keep_login_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.member_keep_login_id_seq TO ops;


--
-- Name: TABLE member_login_ip; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_login_ip TO app;
GRANT SELECT ON TABLE kasl.member_login_ip TO backup;
GRANT SELECT ON TABLE kasl.member_login_ip TO ops;


--
-- Name: SEQUENCE member_login_ip_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.member_login_ip_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.member_login_ip_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.member_login_ip_id_seq TO ops;


--
-- Name: TABLE member_passkey_handle; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_passkey_handle TO app;
GRANT SELECT ON TABLE kasl.member_passkey_handle TO backup;
GRANT SELECT ON TABLE kasl.member_passkey_handle TO ops;


--
-- Name: TABLE member_reset_notice; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_reset_notice TO app;
GRANT SELECT ON TABLE kasl.member_reset_notice TO backup;
GRANT SELECT ON TABLE kasl.member_reset_notice TO ops;


--
-- Name: TABLE member_scheduled_suspension; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_scheduled_suspension TO app;
GRANT SELECT ON TABLE kasl.member_scheduled_suspension TO backup;
GRANT SELECT ON TABLE kasl.member_scheduled_suspension TO ops;


--
-- Name: SEQUENCE member_scheduled_suspension_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.member_scheduled_suspension_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.member_scheduled_suspension_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.member_scheduled_suspension_id_seq TO ops;


--
-- Name: TABLE member_session; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_session TO app;
GRANT SELECT ON TABLE kasl.member_session TO ops;
GRANT MAINTAIN ON TABLE kasl.member_session TO backup;


--
-- Name: SEQUENCE member_session_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.member_session_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.member_session_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.member_session_id_seq TO ops;


--
-- Name: TABLE member_social; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_social TO app;
GRANT SELECT ON TABLE kasl.member_social TO backup;
GRANT SELECT ON TABLE kasl.member_social TO ops;


--
-- Name: SEQUENCE member_social_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.member_social_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.member_social_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.member_social_id_seq TO ops;


--
-- Name: TABLE member_terms_history; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_terms_history TO app;
GRANT SELECT ON TABLE kasl.member_terms_history TO backup;
GRANT SELECT ON TABLE kasl.member_terms_history TO ops;


--
-- Name: TABLE member_token; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_token TO app;
GRANT SELECT ON TABLE kasl.member_token TO backup;
GRANT SELECT ON TABLE kasl.member_token TO ops;


--
-- Name: SEQUENCE member_token_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.member_token_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.member_token_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.member_token_id_seq TO ops;


--
-- Name: TABLE member_upload; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_upload TO app;
GRANT SELECT ON TABLE kasl.member_upload TO backup;
GRANT SELECT ON TABLE kasl.member_upload TO ops;


--
-- Name: SEQUENCE member_upload_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.member_upload_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.member_upload_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.member_upload_id_seq TO ops;


--
-- Name: TABLE member_usage_notice_refusal; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.member_usage_notice_refusal TO app;
GRANT SELECT ON TABLE kasl.member_usage_notice_refusal TO backup;
GRANT SELECT ON TABLE kasl.member_usage_notice_refusal TO ops;


--
-- Name: TABLE policy_document; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.policy_document TO app;
GRANT SELECT ON TABLE kasl.policy_document TO backup;
GRANT SELECT ON TABLE kasl.policy_document TO ops;


--
-- Name: SEQUENCE policy_document_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.policy_document_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.policy_document_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.policy_document_id_seq TO ops;


--
-- Name: TABLE popup_zone_item; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.popup_zone_item TO app;
GRANT SELECT ON TABLE kasl.popup_zone_item TO backup;
GRANT SELECT ON TABLE kasl.popup_zone_item TO ops;


--
-- Name: SEQUENCE popup_zone_item_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.popup_zone_item_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.popup_zone_item_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.popup_zone_item_id_seq TO ops;


--
-- Name: TABLE privacy_incident; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.privacy_incident TO app;
GRANT SELECT ON TABLE kasl.privacy_incident TO backup;
GRANT SELECT ON TABLE kasl.privacy_incident TO ops;


--
-- Name: TABLE privacy_incident_form_recipient; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.privacy_incident_form_recipient TO app;
GRANT SELECT ON TABLE kasl.privacy_incident_form_recipient TO backup;
GRANT SELECT ON TABLE kasl.privacy_incident_form_recipient TO ops;


--
-- Name: SEQUENCE privacy_incident_form_recipient_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.privacy_incident_form_recipient_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.privacy_incident_form_recipient_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.privacy_incident_form_recipient_id_seq TO ops;


--
-- Name: SEQUENCE privacy_incident_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.privacy_incident_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.privacy_incident_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.privacy_incident_id_seq TO ops;


--
-- Name: TABLE privacy_incident_notice; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.privacy_incident_notice TO app;
GRANT SELECT ON TABLE kasl.privacy_incident_notice TO backup;
GRANT SELECT ON TABLE kasl.privacy_incident_notice TO ops;


--
-- Name: TABLE privacy_incident_notice_draft; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.privacy_incident_notice_draft TO app;
GRANT SELECT ON TABLE kasl.privacy_incident_notice_draft TO backup;
GRANT SELECT ON TABLE kasl.privacy_incident_notice_draft TO ops;


--
-- Name: SEQUENCE privacy_incident_notice_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.privacy_incident_notice_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.privacy_incident_notice_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.privacy_incident_notice_id_seq TO ops;


--
-- Name: TABLE privacy_provision; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.privacy_provision TO app;
GRANT SELECT ON TABLE kasl.privacy_provision TO backup;
GRANT SELECT ON TABLE kasl.privacy_provision TO ops;


--
-- Name: SEQUENCE privacy_provision_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.privacy_provision_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.privacy_provision_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.privacy_provision_id_seq TO ops;


--
-- Name: TABLE privacy_provision_scope; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.privacy_provision_scope TO app;
GRANT SELECT ON TABLE kasl.privacy_provision_scope TO backup;
GRANT SELECT ON TABLE kasl.privacy_provision_scope TO ops;


--
-- Name: SEQUENCE privacy_provision_scope_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.privacy_provision_scope_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.privacy_provision_scope_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.privacy_provision_scope_id_seq TO ops;


--
-- Name: TABLE privacy_provision_subject; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.privacy_provision_subject TO app;
GRANT SELECT ON TABLE kasl.privacy_provision_subject TO backup;
GRANT SELECT ON TABLE kasl.privacy_provision_subject TO ops;


--
-- Name: TABLE privacy_recipient; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.privacy_recipient TO app;
GRANT SELECT ON TABLE kasl.privacy_recipient TO backup;
GRANT SELECT ON TABLE kasl.privacy_recipient TO ops;


--
-- Name: SEQUENCE privacy_recipient_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.privacy_recipient_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.privacy_recipient_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.privacy_recipient_id_seq TO ops;


--
-- Name: TABLE privacy_recipient_revision; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.privacy_recipient_revision TO app;
GRANT SELECT ON TABLE kasl.privacy_recipient_revision TO backup;
GRANT SELECT ON TABLE kasl.privacy_recipient_revision TO ops;


--
-- Name: TABLE privacy_request; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.privacy_request TO app;
GRANT SELECT ON TABLE kasl.privacy_request TO backup;
GRANT SELECT ON TABLE kasl.privacy_request TO ops;


--
-- Name: TABLE privacy_request_content; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.privacy_request_content TO app;
GRANT SELECT ON TABLE kasl.privacy_request_content TO backup;
GRANT SELECT ON TABLE kasl.privacy_request_content TO ops;


--
-- Name: SEQUENCE privacy_request_content_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.privacy_request_content_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.privacy_request_content_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.privacy_request_content_id_seq TO ops;


--
-- Name: SEQUENCE privacy_request_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.privacy_request_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.privacy_request_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.privacy_request_id_seq TO ops;


--
-- Name: TABLE privacy_request_recipient_check; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.privacy_request_recipient_check TO app;
GRANT SELECT ON TABLE kasl.privacy_request_recipient_check TO backup;
GRANT SELECT ON TABLE kasl.privacy_request_recipient_check TO ops;


--
-- Name: TABLE privacy_request_subject; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.privacy_request_subject TO app;
GRANT SELECT ON TABLE kasl.privacy_request_subject TO backup;
GRANT SELECT ON TABLE kasl.privacy_request_subject TO ops;


--
-- Name: TABLE privacy_request_unlisted_check; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.privacy_request_unlisted_check TO app;
GRANT SELECT ON TABLE kasl.privacy_request_unlisted_check TO backup;
GRANT SELECT ON TABLE kasl.privacy_request_unlisted_check TO ops;


--
-- Name: TABLE privacy_request_withdrawn; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.privacy_request_withdrawn TO app;
GRANT SELECT ON TABLE kasl.privacy_request_withdrawn TO backup;
GRANT SELECT ON TABLE kasl.privacy_request_withdrawn TO ops;


--
-- Name: TABLE rate_limit; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.rate_limit TO app;
GRANT SELECT ON TABLE kasl.rate_limit TO ops;
GRANT MAINTAIN ON TABLE kasl.rate_limit TO backup;


--
-- Name: TABLE redirect; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.redirect TO app;
GRANT SELECT ON TABLE kasl.redirect TO backup;
GRANT SELECT ON TABLE kasl.redirect TO ops;


--
-- Name: SEQUENCE redirect_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.redirect_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.redirect_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.redirect_id_seq TO ops;


--
-- Name: TABLE replay_run; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.replay_run TO app;
GRANT SELECT ON TABLE kasl.replay_run TO backup;
GRANT SELECT ON TABLE kasl.replay_run TO ops;


--
-- Name: SEQUENCE replay_run_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.replay_run_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.replay_run_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.replay_run_id_seq TO ops;


--
-- Name: TABLE report; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.report TO app;
GRANT SELECT ON TABLE kasl.report TO backup;
GRANT SELECT ON TABLE kasl.report TO ops;


--
-- Name: TABLE report_contact; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.report_contact TO app;
GRANT SELECT ON TABLE kasl.report_contact TO backup;
GRANT SELECT ON TABLE kasl.report_contact TO ops;


--
-- Name: SEQUENCE report_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.report_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.report_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.report_id_seq TO ops;


--
-- Name: TABLE retention_hold; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.retention_hold TO app;
GRANT SELECT ON TABLE kasl.retention_hold TO backup;
GRANT SELECT ON TABLE kasl.retention_hold TO ops;


--
-- Name: TABLE retention_hold_grace; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.retention_hold_grace TO app;
GRANT SELECT ON TABLE kasl.retention_hold_grace TO backup;
GRANT SELECT ON TABLE kasl.retention_hold_grace TO ops;


--
-- Name: SEQUENCE retention_hold_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.retention_hold_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.retention_hold_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.retention_hold_id_seq TO ops;


--
-- Name: TABLE retention_setting_applied; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.retention_setting_applied TO app;
GRANT SELECT ON TABLE kasl.retention_setting_applied TO backup;
GRANT SELECT ON TABLE kasl.retention_setting_applied TO ops;


--
-- Name: TABLE scheduled_publish_failure; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.scheduled_publish_failure TO app;
GRANT SELECT ON TABLE kasl.scheduled_publish_failure TO backup;
GRANT SELECT ON TABLE kasl.scheduled_publish_failure TO ops;


--
-- Name: TABLE schema_history; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT ON TABLE kasl.schema_history TO backup;
GRANT SELECT ON TABLE kasl.schema_history TO app;
GRANT SELECT ON TABLE kasl.schema_history TO ops;


--
-- Name: TABLE schema_history_ai; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT ON TABLE kasl.schema_history_ai TO backup;
GRANT SELECT ON TABLE kasl.schema_history_ai TO app;
GRANT SELECT ON TABLE kasl.schema_history_ai TO ops;


--
-- Name: TABLE schema_history_board; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT ON TABLE kasl.schema_history_board TO backup;
GRANT SELECT ON TABLE kasl.schema_history_board TO app;
GRANT SELECT ON TABLE kasl.schema_history_board TO ops;


--
-- Name: TABLE schema_history_comment; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT ON TABLE kasl.schema_history_comment TO backup;
GRANT SELECT ON TABLE kasl.schema_history_comment TO app;
GRANT SELECT ON TABLE kasl.schema_history_comment TO ops;


--
-- Name: TABLE schema_history_comment_member; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT ON TABLE kasl.schema_history_comment_member TO backup;
GRANT SELECT ON TABLE kasl.schema_history_comment_member TO app;
GRANT SELECT ON TABLE kasl.schema_history_comment_member TO ops;


--
-- Name: TABLE schema_history_member; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT ON TABLE kasl.schema_history_member TO backup;
GRANT SELECT ON TABLE kasl.schema_history_member TO app;
GRANT SELECT ON TABLE kasl.schema_history_member TO ops;


--
-- Name: TABLE schema_history_moderation; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT ON TABLE kasl.schema_history_moderation TO backup;
GRANT SELECT ON TABLE kasl.schema_history_moderation TO app;
GRANT SELECT ON TABLE kasl.schema_history_moderation TO ops;


--
-- Name: TABLE setting; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.setting TO app;
GRANT SELECT ON TABLE kasl.setting TO backup;
GRANT SELECT ON TABLE kasl.setting TO ops;


--
-- Name: TABLE shedlock; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.shedlock TO app;
GRANT SELECT ON TABLE kasl.shedlock TO backup;
GRANT SELECT ON TABLE kasl.shedlock TO ops;


--
-- Name: TABLE site_holiday; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.site_holiday TO app;
GRANT SELECT ON TABLE kasl.site_holiday TO backup;
GRANT SELECT ON TABLE kasl.site_holiday TO ops;


--
-- Name: TABLE site_holiday_check; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.site_holiday_check TO app;
GRANT SELECT ON TABLE kasl.site_holiday_check TO backup;
GRANT SELECT ON TABLE kasl.site_holiday_check TO ops;


--
-- Name: SEQUENCE site_holiday_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.site_holiday_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.site_holiday_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.site_holiday_id_seq TO ops;


--
-- Name: TABLE spring_session; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.spring_session TO app;
GRANT SELECT ON TABLE kasl.spring_session TO ops;
GRANT MAINTAIN ON TABLE kasl.spring_session TO backup;


--
-- Name: TABLE spring_session_attributes; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.spring_session_attributes TO app;
GRANT SELECT ON TABLE kasl.spring_session_attributes TO ops;
GRANT MAINTAIN ON TABLE kasl.spring_session_attributes TO backup;


--
-- Name: TABLE trash_retention_restart; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.trash_retention_restart TO app;
GRANT SELECT ON TABLE kasl.trash_retention_restart TO backup;
GRANT SELECT ON TABLE kasl.trash_retention_restart TO ops;


--
-- Name: TABLE view_count; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.view_count TO app;
GRANT SELECT ON TABLE kasl.view_count TO backup;
GRANT SELECT ON TABLE kasl.view_count TO ops;


--
-- Name: TABLE work_hours; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.work_hours TO app;
GRANT SELECT ON TABLE kasl.work_hours TO backup;
GRANT SELECT ON TABLE kasl.work_hours TO ops;


--
-- Name: TABLE work_hours_day; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.work_hours_day TO app;
GRANT SELECT ON TABLE kasl.work_hours_day TO backup;
GRANT SELECT ON TABLE kasl.work_hours_day TO ops;


--
-- Name: TABLE work_hours_exemption; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl.work_hours_exemption TO app;
GRANT SELECT ON TABLE kasl.work_hours_exemption TO backup;
GRANT SELECT ON TABLE kasl.work_hours_exemption TO ops;


--
-- Name: SEQUENCE work_hours_exemption_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.work_hours_exemption_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.work_hours_exemption_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.work_hours_exemption_id_seq TO ops;


--
-- Name: SEQUENCE work_hours_id_seq; Type: ACL; Schema: kasl; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl.work_hours_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl.work_hours_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl.work_hours_id_seq TO ops;


--
-- Name: TABLE access_review; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.access_review TO backup;
GRANT SELECT ON TABLE kasl_audit.access_review TO ops;
GRANT SELECT ON TABLE kasl_audit.access_review TO app;


--
-- Name: COLUMN access_review.reviewed_at; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(reviewed_at) ON TABLE kasl_audit.access_review TO app;


--
-- Name: COLUMN access_review.reviewer_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(reviewer_id) ON TABLE kasl_audit.access_review TO app;


--
-- Name: COLUMN access_review.reviewer_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(reviewer_name) ON TABLE kasl_audit.access_review TO app;


--
-- Name: COLUMN access_review.reviewer_role; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(reviewer_role) ON TABLE kasl_audit.access_review TO app;


--
-- Name: COLUMN access_review.period_from; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(period_from) ON TABLE kasl_audit.access_review TO app;


--
-- Name: COLUMN access_review.period_to; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(period_to) ON TABLE kasl_audit.access_review TO app;


--
-- Name: COLUMN access_review.opinion; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(opinion) ON TABLE kasl_audit.access_review TO app;


--
-- Name: COLUMN access_review.server_access_checked; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(server_access_checked) ON TABLE kasl_audit.access_review TO app;


--
-- Name: COLUMN access_review.anomalies; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(anomalies) ON TABLE kasl_audit.access_review TO app;


--
-- Name: COLUMN access_review.actions; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(actions) ON TABLE kasl_audit.access_review TO app;


--
-- Name: SEQUENCE access_review_id_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.access_review_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.access_review_id_seq TO ops;


--
-- Name: TABLE account_review; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.account_review TO backup;
GRANT SELECT ON TABLE kasl_audit.account_review TO ops;
GRANT SELECT ON TABLE kasl_audit.account_review TO app;


--
-- Name: COLUMN account_review.reviewed_at; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(reviewed_at) ON TABLE kasl_audit.account_review TO app;


--
-- Name: COLUMN account_review.reviewer_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(reviewer_id) ON TABLE kasl_audit.account_review TO app;


--
-- Name: COLUMN account_review.reviewer_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(reviewer_name) ON TABLE kasl_audit.account_review TO app;


--
-- Name: COLUMN account_review.reviewer_role; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(reviewer_role) ON TABLE kasl_audit.account_review TO app;


--
-- Name: COLUMN account_review.opinion; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(opinion) ON TABLE kasl_audit.account_review TO app;


--
-- Name: COLUMN account_review.kept_count; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(kept_count) ON TABLE kasl_audit.account_review TO app;


--
-- Name: COLUMN account_review.changed_count; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(changed_count) ON TABLE kasl_audit.account_review TO app;


--
-- Name: COLUMN account_review.suspended_count; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(suspended_count) ON TABLE kasl_audit.account_review TO app;


--
-- Name: SEQUENCE account_review_id_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.account_review_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.account_review_id_seq TO ops;


--
-- Name: TABLE account_review_item; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.account_review_item TO backup;
GRANT SELECT ON TABLE kasl_audit.account_review_item TO ops;
GRANT SELECT ON TABLE kasl_audit.account_review_item TO app;


--
-- Name: COLUMN account_review_item.account_review_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(account_review_id) ON TABLE kasl_audit.account_review_item TO app;


--
-- Name: COLUMN account_review_item.admin_user_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(admin_user_id) ON TABLE kasl_audit.account_review_item TO app;


--
-- Name: COLUMN account_review_item.username; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(username) ON TABLE kasl_audit.account_review_item TO app;


--
-- Name: COLUMN account_review_item.display_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(display_name) ON TABLE kasl_audit.account_review_item TO app;


--
-- Name: COLUMN account_review_item.role_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(role_name) ON TABLE kasl_audit.account_review_item TO app;


--
-- Name: COLUMN account_review_item.decision; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(decision) ON TABLE kasl_audit.account_review_item TO app;


--
-- Name: COLUMN account_review_item.new_role_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(new_role_name) ON TABLE kasl_audit.account_review_item TO app;


--
-- Name: COLUMN account_review_item.reason; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(reason) ON TABLE kasl_audit.account_review_item TO app;


--
-- Name: SEQUENCE account_review_item_id_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.account_review_item_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.account_review_item_id_seq TO ops;


--
-- Name: TABLE audit_check; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.audit_check TO backup;
GRANT SELECT ON TABLE kasl_audit.audit_check TO ops;
GRANT SELECT ON TABLE kasl_audit.audit_check TO app;


--
-- Name: COLUMN audit_check.audit_log_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(audit_log_id) ON TABLE kasl_audit.audit_check TO app;


--
-- Name: COLUMN audit_check.kind; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(kind) ON TABLE kasl_audit.audit_check TO app;


--
-- Name: COLUMN audit_check.verdict; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(verdict) ON TABLE kasl_audit.audit_check TO app;


--
-- Name: COLUMN audit_check.note; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(note) ON TABLE kasl_audit.audit_check TO app;


--
-- Name: COLUMN audit_check.follow_ups; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(follow_ups) ON TABLE kasl_audit.audit_check TO app;


--
-- Name: COLUMN audit_check.follow_up_other; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(follow_up_other) ON TABLE kasl_audit.audit_check TO app;


--
-- Name: COLUMN audit_check.request_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(request_id) ON TABLE kasl_audit.audit_check TO app;


--
-- Name: COLUMN audit_check.subject_admin_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(subject_admin_id) ON TABLE kasl_audit.audit_check TO app;


--
-- Name: COLUMN audit_check.subject_admin_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(subject_admin_name) ON TABLE kasl_audit.audit_check TO app;


--
-- Name: COLUMN audit_check.recorded_by_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_id) ON TABLE kasl_audit.audit_check TO app;


--
-- Name: COLUMN audit_check.recorded_by_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_name) ON TABLE kasl_audit.audit_check TO app;


--
-- Name: COLUMN audit_check.recorded_by_role; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_role) ON TABLE kasl_audit.audit_check TO app;


--
-- Name: SEQUENCE audit_check_id_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.audit_check_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.audit_check_id_seq TO ops;


--
-- Name: TABLE audit_log; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.audit_log TO backup;
GRANT SELECT ON TABLE kasl_audit.audit_log TO ops;
GRANT SELECT ON TABLE kasl_audit.audit_log TO app;


--
-- Name: COLUMN audit_log.actor_type; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(actor_type) ON TABLE kasl_audit.audit_log TO app;


--
-- Name: COLUMN audit_log.actor_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(actor_id) ON TABLE kasl_audit.audit_log TO app;


--
-- Name: COLUMN audit_log.actor_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(actor_name) ON TABLE kasl_audit.audit_log TO app;


--
-- Name: COLUMN audit_log.channel; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(channel) ON TABLE kasl_audit.audit_log TO app;


--
-- Name: COLUMN audit_log.action; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(action) ON TABLE kasl_audit.audit_log TO app;


--
-- Name: COLUMN audit_log.target_type; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(target_type) ON TABLE kasl_audit.audit_log TO app;


--
-- Name: COLUMN audit_log.target_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(target_id) ON TABLE kasl_audit.audit_log TO app;


--
-- Name: COLUMN audit_log.target_label; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(target_label) ON TABLE kasl_audit.audit_log TO app;


--
-- Name: COLUMN audit_log.subject_ref; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(subject_ref) ON TABLE kasl_audit.audit_log TO app;


--
-- Name: COLUMN audit_log.detail; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(detail) ON TABLE kasl_audit.audit_log TO app;


--
-- Name: COLUMN audit_log.ip; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(ip) ON TABLE kasl_audit.audit_log TO app;


--
-- Name: COLUMN audit_log.user_agent; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(user_agent) ON TABLE kasl_audit.audit_log TO app;


--
-- Name: SEQUENCE audit_log_id_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.audit_log_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.audit_log_id_seq TO ops;


--
-- Name: TABLE audit_seal; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.audit_seal TO backup;
GRANT SELECT ON TABLE kasl_audit.audit_seal TO ops;
GRANT SELECT ON TABLE kasl_audit.audit_seal TO app;


--
-- Name: SEQUENCE audit_seal_seq_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.audit_seal_seq_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.audit_seal_seq_seq TO ops;


--
-- Name: TABLE dormant_account_keep; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.dormant_account_keep TO backup;
GRANT SELECT ON TABLE kasl_audit.dormant_account_keep TO ops;
GRANT SELECT ON TABLE kasl_audit.dormant_account_keep TO app;


--
-- Name: COLUMN dormant_account_keep.decided_at; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(decided_at) ON TABLE kasl_audit.dormant_account_keep TO app;


--
-- Name: COLUMN dormant_account_keep.admin_user_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(admin_user_id) ON TABLE kasl_audit.dormant_account_keep TO app;


--
-- Name: COLUMN dormant_account_keep.username; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(username) ON TABLE kasl_audit.dormant_account_keep TO app;


--
-- Name: COLUMN dormant_account_keep.display_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(display_name) ON TABLE kasl_audit.dormant_account_keep TO app;


--
-- Name: COLUMN dormant_account_keep.role_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(role_name) ON TABLE kasl_audit.dormant_account_keep TO app;


--
-- Name: COLUMN dormant_account_keep.reason; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(reason) ON TABLE kasl_audit.dormant_account_keep TO app;


--
-- Name: COLUMN dormant_account_keep.next_notice_at; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(next_notice_at) ON TABLE kasl_audit.dormant_account_keep TO app;


--
-- Name: COLUMN dormant_account_keep.decided_by_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(decided_by_id) ON TABLE kasl_audit.dormant_account_keep TO app;


--
-- Name: COLUMN dormant_account_keep.decided_by_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(decided_by_name) ON TABLE kasl_audit.dormant_account_keep TO app;


--
-- Name: COLUMN dormant_account_keep.decided_by_role; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(decided_by_role) ON TABLE kasl_audit.dormant_account_keep TO app;


--
-- Name: SEQUENCE dormant_account_keep_id_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.dormant_account_keep_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.dormant_account_keep_id_seq TO ops;


--
-- Name: TABLE malware_scan_log; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.malware_scan_log TO backup;
GRANT SELECT ON TABLE kasl_audit.malware_scan_log TO ops;
GRANT SELECT ON TABLE kasl_audit.malware_scan_log TO app;


--
-- Name: COLUMN malware_scan_log.kind; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(kind) ON TABLE kasl_audit.malware_scan_log TO app;


--
-- Name: COLUMN malware_scan_log.started_at; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(started_at) ON TABLE kasl_audit.malware_scan_log TO app;


--
-- Name: COLUMN malware_scan_log.finished_at; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(finished_at) ON TABLE kasl_audit.malware_scan_log TO app;


--
-- Name: COLUMN malware_scan_log.result; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(result) ON TABLE kasl_audit.malware_scan_log TO app;


--
-- Name: COLUMN malware_scan_log.signature_version; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(signature_version) ON TABLE kasl_audit.malware_scan_log TO app;


--
-- Name: COLUMN malware_scan_log.scanned_files; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(scanned_files) ON TABLE kasl_audit.malware_scan_log TO app;


--
-- Name: COLUMN malware_scan_log.detections; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(detections) ON TABLE kasl_audit.malware_scan_log TO app;


--
-- Name: SEQUENCE malware_scan_log_id_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.malware_scan_log_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.malware_scan_log_id_seq TO ops;


--
-- Name: TABLE plan_review; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.plan_review TO backup;
GRANT SELECT ON TABLE kasl_audit.plan_review TO ops;
GRANT SELECT ON TABLE kasl_audit.plan_review TO app;


--
-- Name: COLUMN plan_review.reviewed_at; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(reviewed_at) ON TABLE kasl_audit.plan_review TO app;


--
-- Name: COLUMN plan_review.reviewer_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(reviewer_id) ON TABLE kasl_audit.plan_review TO app;


--
-- Name: COLUMN plan_review.reviewer_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(reviewer_name) ON TABLE kasl_audit.plan_review TO app;


--
-- Name: COLUMN plan_review.reviewer_role; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(reviewer_role) ON TABLE kasl_audit.plan_review TO app;


--
-- Name: COLUMN plan_review.reviewed_on; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(reviewed_on) ON TABLE kasl_audit.plan_review TO app;


--
-- Name: COLUMN plan_review.plan_version; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(plan_version) ON TABLE kasl_audit.plan_review TO app;


--
-- Name: COLUMN plan_review.summary; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(summary) ON TABLE kasl_audit.plan_review TO app;


--
-- Name: COLUMN plan_review.checklist_revision; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(checklist_revision) ON TABLE kasl_audit.plan_review TO app;


--
-- Name: TABLE plan_review_action; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.plan_review_action TO backup;
GRANT SELECT ON TABLE kasl_audit.plan_review_action TO ops;
GRANT SELECT ON TABLE kasl_audit.plan_review_action TO app;


--
-- Name: COLUMN plan_review_action.plan_review_item_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(plan_review_item_id) ON TABLE kasl_audit.plan_review_action TO app;


--
-- Name: COLUMN plan_review_action.kind; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(kind) ON TABLE kasl_audit.plan_review_action TO app;


--
-- Name: COLUMN plan_review_action.done_on; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(done_on) ON TABLE kasl_audit.plan_review_action TO app;


--
-- Name: COLUMN plan_review_action.done_by; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(done_by) ON TABLE kasl_audit.plan_review_action TO app;


--
-- Name: COLUMN plan_review_action.note; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(note) ON TABLE kasl_audit.plan_review_action TO app;


--
-- Name: COLUMN plan_review_action.evidence; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(evidence) ON TABLE kasl_audit.plan_review_action TO app;


--
-- Name: COLUMN plan_review_action.new_due_on; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(new_due_on) ON TABLE kasl_audit.plan_review_action TO app;


--
-- Name: COLUMN plan_review_action.recorded_by_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_id) ON TABLE kasl_audit.plan_review_action TO app;


--
-- Name: COLUMN plan_review_action.recorded_by_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_name) ON TABLE kasl_audit.plan_review_action TO app;


--
-- Name: COLUMN plan_review_action.recorded_by_role; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_role) ON TABLE kasl_audit.plan_review_action TO app;


--
-- Name: SEQUENCE plan_review_action_id_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.plan_review_action_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.plan_review_action_id_seq TO ops;


--
-- Name: SEQUENCE plan_review_id_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.plan_review_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.plan_review_id_seq TO ops;


--
-- Name: TABLE plan_review_item; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.plan_review_item TO backup;
GRANT SELECT ON TABLE kasl_audit.plan_review_item TO ops;
GRANT SELECT ON TABLE kasl_audit.plan_review_item TO app;


--
-- Name: COLUMN plan_review_item.plan_review_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(plan_review_id) ON TABLE kasl_audit.plan_review_item TO app;


--
-- Name: COLUMN plan_review_item.item_key; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(item_key) ON TABLE kasl_audit.plan_review_item TO app;


--
-- Name: COLUMN plan_review_item.item_no; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(item_no) ON TABLE kasl_audit.plan_review_item TO app;


--
-- Name: COLUMN plan_review_item.item_title; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(item_title) ON TABLE kasl_audit.plan_review_item TO app;


--
-- Name: COLUMN plan_review_item.basis; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(basis) ON TABLE kasl_audit.plan_review_item TO app;


--
-- Name: COLUMN plan_review_item.status; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(status) ON TABLE kasl_audit.plan_review_item TO app;


--
-- Name: COLUMN plan_review_item.memo; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(memo) ON TABLE kasl_audit.plan_review_item TO app;


--
-- Name: COLUMN plan_review_item.action; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(action) ON TABLE kasl_audit.plan_review_item TO app;


--
-- Name: COLUMN plan_review_item.action_due_on; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(action_due_on) ON TABLE kasl_audit.plan_review_item TO app;


--
-- Name: COLUMN plan_review_item.group_key; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(group_key) ON TABLE kasl_audit.plan_review_item TO app;


--
-- Name: COLUMN plan_review_item.check_key; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(check_key) ON TABLE kasl_audit.plan_review_item TO app;


--
-- Name: COLUMN plan_review_item.check_text; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(check_text) ON TABLE kasl_audit.plan_review_item TO app;


--
-- Name: SEQUENCE plan_review_item_id_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.plan_review_item_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.plan_review_item_id_seq TO ops;


--
-- Name: TABLE privacy_training; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.privacy_training TO backup;
GRANT SELECT ON TABLE kasl_audit.privacy_training TO ops;
GRANT SELECT ON TABLE kasl_audit.privacy_training TO app;


--
-- Name: COLUMN privacy_training.trained_on; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(trained_on) ON TABLE kasl_audit.privacy_training TO app;


--
-- Name: COLUMN privacy_training.other_audience; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(other_audience) ON TABLE kasl_audit.privacy_training TO app;


--
-- Name: COLUMN privacy_training.summary; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(summary) ON TABLE kasl_audit.privacy_training TO app;


--
-- Name: COLUMN privacy_training.recorded_by_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_id) ON TABLE kasl_audit.privacy_training TO app;


--
-- Name: COLUMN privacy_training.recorded_by_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_name) ON TABLE kasl_audit.privacy_training TO app;


--
-- Name: COLUMN privacy_training.recorded_by_role; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_role) ON TABLE kasl_audit.privacy_training TO app;


--
-- Name: TABLE privacy_training_attendee; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.privacy_training_attendee TO backup;
GRANT SELECT ON TABLE kasl_audit.privacy_training_attendee TO ops;
GRANT SELECT ON TABLE kasl_audit.privacy_training_attendee TO app;


--
-- Name: COLUMN privacy_training_attendee.privacy_training_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(privacy_training_id) ON TABLE kasl_audit.privacy_training_attendee TO app;


--
-- Name: COLUMN privacy_training_attendee.admin_user_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(admin_user_id) ON TABLE kasl_audit.privacy_training_attendee TO app;


--
-- Name: COLUMN privacy_training_attendee.display_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(display_name) ON TABLE kasl_audit.privacy_training_attendee TO app;


--
-- Name: SEQUENCE privacy_training_attendee_id_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.privacy_training_attendee_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.privacy_training_attendee_id_seq TO ops;


--
-- Name: SEQUENCE privacy_training_id_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.privacy_training_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.privacy_training_id_seq TO ops;


--
-- Name: TABLE scale_duty_check; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.scale_duty_check TO backup;
GRANT SELECT ON TABLE kasl_audit.scale_duty_check TO ops;
GRANT SELECT ON TABLE kasl_audit.scale_duty_check TO app;


--
-- Name: COLUMN scale_duty_check.duty; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(duty) ON TABLE kasl_audit.scale_duty_check TO app;


--
-- Name: COLUMN scale_duty_check.status; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(status) ON TABLE kasl_audit.scale_duty_check TO app;


--
-- Name: COLUMN scale_duty_check.checked_on; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(checked_on) ON TABLE kasl_audit.scale_duty_check TO app;


--
-- Name: COLUMN scale_duty_check.recorded_by_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_id) ON TABLE kasl_audit.scale_duty_check TO app;


--
-- Name: COLUMN scale_duty_check.recorded_by_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_name) ON TABLE kasl_audit.scale_duty_check TO app;


--
-- Name: COLUMN scale_duty_check.recorded_by_role; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_role) ON TABLE kasl_audit.scale_duty_check TO app;


--
-- Name: SEQUENCE scale_duty_check_id_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.scale_duty_check_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.scale_duty_check_id_seq TO ops;


--
-- Name: TABLE usage_notice; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.usage_notice TO backup;
GRANT SELECT ON TABLE kasl_audit.usage_notice TO ops;
GRANT SELECT ON TABLE kasl_audit.usage_notice TO app;


--
-- Name: COLUMN usage_notice.noticed_on; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(noticed_on) ON TABLE kasl_audit.usage_notice TO app;


--
-- Name: COLUMN usage_notice.method; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(method) ON TABLE kasl_audit.usage_notice TO app;


--
-- Name: COLUMN usage_notice.channel; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(channel) ON TABLE kasl_audit.usage_notice TO app;


--
-- Name: COLUMN usage_notice.recipient_count; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recipient_count) ON TABLE kasl_audit.usage_notice TO app;


--
-- Name: COLUMN usage_notice.summary; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(summary) ON TABLE kasl_audit.usage_notice TO app;


--
-- Name: COLUMN usage_notice.recorded_by_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_id) ON TABLE kasl_audit.usage_notice TO app;


--
-- Name: COLUMN usage_notice.recorded_by_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_name) ON TABLE kasl_audit.usage_notice TO app;


--
-- Name: COLUMN usage_notice.recorded_by_role; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_role) ON TABLE kasl_audit.usage_notice TO app;


--
-- Name: COLUMN usage_notice.mail_batch_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(mail_batch_id) ON TABLE kasl_audit.usage_notice TO app;


--
-- Name: SEQUENCE usage_notice_id_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.usage_notice_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.usage_notice_id_seq TO ops;


--
-- Name: TABLE usage_notice_target; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON TABLE kasl_audit.usage_notice_target TO backup;
GRANT SELECT ON TABLE kasl_audit.usage_notice_target TO ops;
GRANT SELECT ON TABLE kasl_audit.usage_notice_target TO app;


--
-- Name: COLUMN usage_notice_target.for_year; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(for_year) ON TABLE kasl_audit.usage_notice_target TO app;


--
-- Name: COLUMN usage_notice_target.target; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(target) ON TABLE kasl_audit.usage_notice_target TO app;


--
-- Name: COLUMN usage_notice_target.counted_total; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(counted_total) ON TABLE kasl_audit.usage_notice_target TO app;


--
-- Name: COLUMN usage_notice_target.recorded_by_id; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_id) ON TABLE kasl_audit.usage_notice_target TO app;


--
-- Name: COLUMN usage_notice_target.recorded_by_name; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_name) ON TABLE kasl_audit.usage_notice_target TO app;


--
-- Name: COLUMN usage_notice_target.recorded_by_role; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT INSERT(recorded_by_role) ON TABLE kasl_audit.usage_notice_target TO app;


--
-- Name: SEQUENCE usage_notice_target_id_seq; Type: ACL; Schema: kasl_audit; Owner: migrator
--

GRANT SELECT ON SEQUENCE kasl_audit.usage_notice_target_id_seq TO backup;
GRANT SELECT ON SEQUENCE kasl_audit.usage_notice_target_id_seq TO ops;


--
-- Name: TABLE hold_snapshot; Type: ACL; Schema: kasl_retained; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl_retained.hold_snapshot TO app;
GRANT SELECT ON TABLE kasl_retained.hold_snapshot TO backup;


--
-- Name: TABLE hold_snapshot_file; Type: ACL; Schema: kasl_retained; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl_retained.hold_snapshot_file TO app;
GRANT SELECT ON TABLE kasl_retained.hold_snapshot_file TO backup;


--
-- Name: SEQUENCE hold_snapshot_file_id_seq; Type: ACL; Schema: kasl_retained; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl_retained.hold_snapshot_file_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl_retained.hold_snapshot_file_id_seq TO backup;


--
-- Name: SEQUENCE hold_snapshot_id_seq; Type: ACL; Schema: kasl_retained; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl_retained.hold_snapshot_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl_retained.hold_snapshot_id_seq TO backup;


--
-- Name: TABLE trade_record; Type: ACL; Schema: kasl_retained; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE kasl_retained.trade_record TO app;
GRANT SELECT ON TABLE kasl_retained.trade_record TO backup;


--
-- Name: SEQUENCE trade_record_id_seq; Type: ACL; Schema: kasl_retained; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE kasl_retained.trade_record_id_seq TO app;
GRANT SELECT ON SEQUENCE kasl_retained.trade_record_id_seq TO backup;


--
-- Name: TABLE example_ordered; Type: ACL; Schema: site; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE site.example_ordered TO app;
GRANT SELECT ON TABLE site.example_ordered TO backup;
GRANT SELECT ON TABLE site.example_ordered TO ops;


--
-- Name: SEQUENCE example_ordered_id_seq; Type: ACL; Schema: site; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE site.example_ordered_id_seq TO app;
GRANT SELECT ON SEQUENCE site.example_ordered_id_seq TO backup;
GRANT SELECT ON SEQUENCE site.example_ordered_id_seq TO ops;


--
-- Name: TABLE example_page; Type: ACL; Schema: site; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE site.example_page TO app;
GRANT SELECT ON TABLE site.example_page TO backup;
GRANT SELECT ON TABLE site.example_page TO ops;


--
-- Name: SEQUENCE example_page_id_seq; Type: ACL; Schema: site; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE site.example_page_id_seq TO app;
GRANT SELECT ON SEQUENCE site.example_page_id_seq TO backup;
GRANT SELECT ON SEQUENCE site.example_page_id_seq TO ops;


--
-- Name: TABLE example_post; Type: ACL; Schema: site; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE site.example_post TO app;
GRANT SELECT ON TABLE site.example_post TO backup;
GRANT SELECT ON TABLE site.example_post TO ops;


--
-- Name: SEQUENCE example_post_id_seq; Type: ACL; Schema: site; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE site.example_post_id_seq TO app;
GRANT SELECT ON SEQUENCE site.example_post_id_seq TO backup;
GRANT SELECT ON SEQUENCE site.example_post_id_seq TO ops;


--
-- Name: TABLE member_post; Type: ACL; Schema: site; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE site.member_post TO app;
GRANT SELECT ON TABLE site.member_post TO backup;
GRANT SELECT ON TABLE site.member_post TO ops;


--
-- Name: SEQUENCE member_post_id_seq; Type: ACL; Schema: site; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE site.member_post_id_seq TO app;
GRANT SELECT ON SEQUENCE site.member_post_id_seq TO backup;
GRANT SELECT ON SEQUENCE site.member_post_id_seq TO ops;


--
-- Name: TABLE sample_order; Type: ACL; Schema: site; Owner: migrator
--

GRANT SELECT,INSERT,DELETE,UPDATE ON TABLE site.sample_order TO app;
GRANT SELECT ON TABLE site.sample_order TO backup;
GRANT SELECT ON TABLE site.sample_order TO ops;


--
-- Name: SEQUENCE sample_order_id_seq; Type: ACL; Schema: site; Owner: migrator
--

GRANT SELECT,USAGE ON SEQUENCE site.sample_order_id_seq TO app;
GRANT SELECT ON SEQUENCE site.sample_order_id_seq TO backup;
GRANT SELECT ON SEQUENCE site.sample_order_id_seq TO ops;


--
-- Name: TABLE schema_history_example_ordered; Type: ACL; Schema: site; Owner: migrator
--

GRANT SELECT ON TABLE site.schema_history_example_ordered TO backup;
GRANT SELECT ON TABLE site.schema_history_example_ordered TO app;
GRANT SELECT ON TABLE site.schema_history_example_ordered TO ops;


--
-- Name: TABLE schema_history_example_page; Type: ACL; Schema: site; Owner: migrator
--

GRANT SELECT ON TABLE site.schema_history_example_page TO backup;
GRANT SELECT ON TABLE site.schema_history_example_page TO app;
GRANT SELECT ON TABLE site.schema_history_example_page TO ops;


--
-- Name: TABLE schema_history_example_post; Type: ACL; Schema: site; Owner: migrator
--

GRANT SELECT ON TABLE site.schema_history_example_post TO backup;
GRANT SELECT ON TABLE site.schema_history_example_post TO app;
GRANT SELECT ON TABLE site.schema_history_example_post TO ops;


--
-- Name: TABLE schema_history_member_post; Type: ACL; Schema: site; Owner: migrator
--

GRANT SELECT ON TABLE site.schema_history_member_post TO backup;
GRANT SELECT ON TABLE site.schema_history_member_post TO app;
GRANT SELECT ON TABLE site.schema_history_member_post TO ops;


--
-- Name: TABLE schema_history_sample_order; Type: ACL; Schema: site; Owner: migrator
--

GRANT SELECT ON TABLE site.schema_history_sample_order TO backup;
GRANT SELECT ON TABLE site.schema_history_sample_order TO app;
GRANT SELECT ON TABLE site.schema_history_sample_order TO ops;


--
-- Name: DEFAULT PRIVILEGES FOR SEQUENCES; Type: DEFAULT ACL; Schema: kasl; Owner: migrator
--

ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA kasl GRANT SELECT,USAGE ON SEQUENCES TO app;
ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA kasl GRANT SELECT ON SEQUENCES TO backup;
ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA kasl GRANT SELECT ON SEQUENCES TO ops;


--
-- Name: DEFAULT PRIVILEGES FOR FUNCTIONS; Type: DEFAULT ACL; Schema: kasl; Owner: migrator
--

ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA kasl GRANT ALL ON FUNCTIONS TO app;


--
-- Name: DEFAULT PRIVILEGES FOR TABLES; Type: DEFAULT ACL; Schema: kasl; Owner: migrator
--

ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA kasl GRANT SELECT,INSERT,DELETE,UPDATE ON TABLES TO app;
ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA kasl GRANT SELECT ON TABLES TO backup;
ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA kasl GRANT SELECT ON TABLES TO ops;


--
-- Name: DEFAULT PRIVILEGES FOR SEQUENCES; Type: DEFAULT ACL; Schema: kasl_audit; Owner: migrator
--

ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA kasl_audit GRANT SELECT ON SEQUENCES TO backup;
ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA kasl_audit GRANT SELECT ON SEQUENCES TO ops;


--
-- Name: DEFAULT PRIVILEGES FOR TABLES; Type: DEFAULT ACL; Schema: kasl_audit; Owner: migrator
--

ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA kasl_audit GRANT SELECT ON TABLES TO backup;
ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA kasl_audit GRANT SELECT ON TABLES TO ops;


--
-- Name: DEFAULT PRIVILEGES FOR SEQUENCES; Type: DEFAULT ACL; Schema: kasl_retained; Owner: migrator
--

ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA kasl_retained GRANT SELECT,USAGE ON SEQUENCES TO app;
ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA kasl_retained GRANT SELECT ON SEQUENCES TO backup;


--
-- Name: DEFAULT PRIVILEGES FOR TABLES; Type: DEFAULT ACL; Schema: kasl_retained; Owner: migrator
--

ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA kasl_retained GRANT SELECT,INSERT,DELETE,UPDATE ON TABLES TO app;
ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA kasl_retained GRANT SELECT ON TABLES TO backup;


--
-- Name: DEFAULT PRIVILEGES FOR SEQUENCES; Type: DEFAULT ACL; Schema: site; Owner: migrator
--

ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA site GRANT SELECT,USAGE ON SEQUENCES TO app;
ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA site GRANT SELECT ON SEQUENCES TO backup;
ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA site GRANT SELECT ON SEQUENCES TO ops;


--
-- Name: DEFAULT PRIVILEGES FOR FUNCTIONS; Type: DEFAULT ACL; Schema: site; Owner: migrator
--

ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA site GRANT ALL ON FUNCTIONS TO app;


--
-- Name: DEFAULT PRIVILEGES FOR TABLES; Type: DEFAULT ACL; Schema: site; Owner: migrator
--

ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA site GRANT SELECT,INSERT,DELETE,UPDATE ON TABLES TO app;
ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA site GRANT SELECT ON TABLES TO backup;
ALTER DEFAULT PRIVILEGES FOR ROLE migrator IN SCHEMA site GRANT SELECT ON TABLES TO ops;


--
-- PostgreSQL database dump complete
--

\unrestrict LatPIHzDfJPxOkswftZq4E1iSRaUvQYBallm1MrGUBboQf8Nw836ecQdeVtcjTY

