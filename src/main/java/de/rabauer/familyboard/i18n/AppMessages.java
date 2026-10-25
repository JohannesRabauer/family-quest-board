package de.rabauer.familyboard.i18n;

import io.quarkus.qute.i18n.Message;
import io.quarkus.qute.i18n.MessageBundle;

/**
 * All UI texts. German is the default; the texts live in {@code messages/msg_de.properties} and
 * {@code messages/msg_en.properties}. Templates use them as {@code {msg:key}}.
 */
@MessageBundle(value = "msg", locale = "de")
public interface AppMessages {

    @Message
    String app_name();

    @Message
    String today();

    @Message
    String back();

    @Message
    String back_to_today();

    @Message
    String back_to_board();

    @Message
    String add();

    @Message
    String save();

    @Message
    String create();

    @Message
    String cancel();

    @Message
    String edit();

    @Message
    String delete();

    @Message
    String approve();

    @Message
    String reject();

    @Message
    String confirm();

    @Message
    String decline();

    @Message
    String logout();

    @Message
    String login_again();

    @Message
    String nav_label();

    @Message
    String nav_my_day();

    @Message
    String nav_family();

    @Message
    String nav_chores();

    @Message
    String nav_shop();

    @Message
    String nav_approvals();

    @Message
    String nav_admin();

    @Message
    String nav_settings();

    @Message
    String points_balance();

    @Message
    String streak_title(int days);

    @Message
    String toast_due();

    @Message
    String toast_error();

    @Message
    String day_prev();

    @Message
    String day_next();

    @Message
    String day_pick();

    @Message
    String board_hello(String name);

    @Message
    String board_of(String name);

    @Message
    String board_progress(int done, int total);

    @Message
    String board_readonly();

    @Message
    String col_todo();

    @Message
    String col_doing();

    @Message
    String col_done();

    @Message
    String col_empty();

    @Message
    String backlog();

    @Message
    String backlog_empty();

    @Message
    String backlog_plan();

    @Message
    String task_new();

    @Message
    String task_edit();

    @Message
    String task_advance();

    @Message
    String task_recurring();

    @Message
    String task_overdue();

    @Message
    String task_approved();

    @Message
    String task_waiting();

    @Message
    String task_delete_confirm();

    @Message
    String plan_today();

    @Message
    String plan_backlog();

    @Message
    String field_title();

    @Message
    String field_title_hint();

    @Message
    String field_emoji();

    @Message
    String field_assignee();

    @Message
    String field_created_by();

    @Message
    String field_date();

    @Message
    String field_date_hint();

    @Message
    String field_time();

    @Message
    String field_time_hint();

    @Message
    String field_points();

    @Message
    String field_points_child();

    @Message
    String field_description();

    @Message
    String field_status();

    @Message
    String field_name();

    @Message
    String field_email();

    @Message
    String field_role();

    @Message
    String field_color();

    @Message
    String field_active();

    @Message
    String field_cost();

    @Message
    String repeat_title();

    @Message
    String repeat_rule();

    @Message
    String repeat_none();

    @Message
    String repeat_daily();

    @Message
    String repeat_weekdays();

    @Message
    String repeat_weekly();

    @Message
    String repeat_monthly();

    @Message
    String repeat_days();

    @Message
    String repeat_day_of_month();

    @Message
    String repeat_end();

    @Message
    String repeat_hint();

    @Message
    String repeat_weekly_on(Object day);

    @Message
    String repeat_monthly_on(Object day);

    @Message
    String repeat_until(String date);

    @Message
    String comments();

    @Message
    String comments_empty();

    @Message
    String comment_hint();

    @Message
    String comment_send();

    @Message
    String family_title();

    @Message
    String family_free_day();

    @Message
    String chores_title();

    @Message
    String chores_intro();

    @Message
    String chores_pick();

    @Message
    String chores_empty();

    @Message
    String shop_title();

    @Message
    String shop_intro(int balance);

    @Message
    String shop_intro_parent();

    @Message
    String shop_redeem();

    @Message
    String shop_missing(int missing);

    @Message
    String shop_confirm(String title, int cost);

    @Message
    String shop_redeemed();

    @Message
    String shop_pending();

    @Message
    String shop_empty();

    @Message
    String points_title();

    @Message
    String points_of(String name);

    @Message
    String points_history();

    @Message
    String points_empty();

    @Message
    String points_adjust();

    @Message
    String points_delta();

    @Message
    String points_note();

    @Message
    String points_note_hint();

    @Message
    String reason_task();

    @Message
    String reason_redeem();

    @Message
    String reason_bonus();

    @Message
    String reason_penalty();

    @Message
    String approvals_title();

    @Message
    String approvals_intro();

    @Message
    String approvals_tasks();

    @Message
    String approvals_redemptions();

    @Message
    String approvals_none();

    @Message
    String admin_title();

    @Message
    String admin_users();

    @Message
    String admin_users_intro();

    @Message
    String admin_add_user();

    @Message
    String admin_chores();

    @Message
    String admin_rewards();

    @Message
    String admin_recurring();

    @Message
    String admin_recurring_intro();

    @Message
    String admin_recurring_empty();

    @Message
    String admin_recurring_stop();

    @Message
    String admin_recurring_stop_confirm();

    @Message
    String role_parent();

    @Message
    String role_child();

    @Message
    String settings_language();

    @Message
    String settings_theme();

    @Message
    String theme_auto();

    @Message
    String theme_light();

    @Message
    String theme_dark();

    @Message
    String settings_notifications();

    @Message
    String settings_morning();

    @Message
    String push_intro();

    @Message
    String push_enable();

    @Message
    String push_disable();

    @Message
    String push_test();

    @Message
    String push_test_sent();

    @Message
    String push_on();

    @Message
    String push_off();

    @Message
    String push_denied();

    @Message
    String push_unsupported();

    @Message
    String push_ios();

    @Message
    String push_due_body(String time);

    @Message
    String push_morning_title(String name);

    @Message
    String push_morning_body(int count);

    @Message
    String push_test_title();

    @Message
    String push_test_body();

    @Message
    String bye_title();

    @Message
    String bye_text();

    @Message
    String not_allowed_title();

    @Message
    String not_allowed_text();

    @Message
    String not_allowed_hint();

    @Message
    String error_title();

    @Message
    String error_forbidden();

    @Message
    String error_not_found();

    @Message
    String error_title_required();

    @Message
    String error_invalid_date();

    @Message
    String error_invalid_time();

    @Message
    String error_invalid_repeat();

    @Message
    String error_invalid_status();

    @Message
    String error_invalid_role();

    @Message
    String error_invalid_email();

    @Message
    String error_invalid_day_of_month();

    @Message
    String error_pick_weekday();

    @Message
    String error_end_before_start();

    @Message
    String error_email_exists();

    @Message
    String error_cannot_demote_self();

    @Message
    String error_comment_empty();

    @Message
    String error_not_enough_points();

    @Message
    String error_reward_inactive();

    @Message
    String error_points_zero();

    @Message
    String anim_all_done_title();

    @Message
    String anim_all_done_text();

    @Message
    String anim_points_gained();

    @Message
    String catalog_new_chore();

    @Message
    String catalog_edit_chore();

    @Message
    String catalog_new_reward();

    @Message
    String catalog_edit_reward();

    @Message
    String catalog_chore_hint();

    @Message
    String catalog_reward_hint();

    @Message
    String catalog_active();

    @Message
    String catalog_hidden();

    @Message
    String catalog_delete_confirm();

    @Message
    String field_emoji_custom();

    @Message
    String chores_intro_parent();

    @Message
    String field_duration();

    @Message
    String field_duration_hint();

    @Message
    String duration_none();

    @Message
    String minutes_short();

    @Message
    String task_start();

    @Message
    String task_finish();

    @Message
    String task_started_toast();

    @Message
    String timer_left();

    @Message
    String timer_up();

    @Message
    String timer_of();

    @Message
    String timer_start();

    @Message
    String timer_continue();

    @Message
    String timer_pause();

    @Message
    String timer_paused();

    @Message
    String timer_reset();

    @Message
    String timer_reset_confirm();

    @Message
    String timer_alarm_stop();

    @Message
    String push_timer_body();

    @Message
    String photos_title();

    @Message
    String photos_add();

    @Message
    String photos_empty();

    @Message
    String photos_delete_confirm();

    @Message
    String photos_uploading();

    @Message
    String photos_uploaded();

    @Message
    String photos_by();

    @Message
    String photos_close();

    @Message
    String photos_prev();

    @Message
    String photos_next();

    @Message
    String field_photos();

    @Message
    String field_photos_hint();

    @Message
    String error_image_type();

    @Message
    String error_image_too_big();

    @Message
    String error_too_many_photos();

    @Message
    String card_go();

    @Message
    String card_finish();

    @Message
    String card_back();

    @Message
    String card_back_todo();

    @Message
    String card_back_doing();

    @Message
    String task_back_todo();

    @Message
    String task_back_doing();

    @Message
    String board_switch();

    @Message
    String family_new_task(String name);

    @Message
    String family_waiting(long count);

    @Message
    String field_points_child_none();

    @Message
    String points_today_note();

    @Message
    String history_title();

    @Message
    String history_open();

    @Message
    String history_empty();

    @Message
    String history_system();

    @Message
    String history_created();

    @Message
    String history_created_chore();

    @Message
    String history_created_recurring();

    @Message
    String history_edited();

    @Message
    String history_series_edited();

    @Message
    String history_moved();

    @Message
    String history_planned(String date);

    @Message
    String history_backlog();

    @Message
    String history_timer_started();

    @Message
    String history_timer_paused();

    @Message
    String history_timer_reset();

    @Message
    String history_commented();

    @Message
    String history_photo_added();

    @Message
    String history_photo_deleted();

    @Message
    String history_approved();

    @Message
    String history_sent_back();

    @Message
    String series_edit();

    @Message
    String series_edit_hint();

    @Message
    String series_edit_link();

    @Message
    String history_field_title();

    @Message
    String history_field_description();

    @Message
    String history_field_assignee();

    @Message
    String history_field_date();

    @Message
    String history_field_time();

    @Message
    String history_field_duration();

    @Message
    String history_field_points();

    @Message
    String history_field_emoji();

    @Message
    String field_primary();

    @Message
    String field_primary_hint();

    @Message
    String field_kind();

    @Message
    String task_extra();

    @Message
    String task_not_primary();

    @Message
    String history_field_primary();

    @Message
    String recent_title();

    @Message
    String recent_hint();

    @Message
    String chores_intro_rules();

    @Message
    String extra_lock_duties(int count);

    @Message
    String extra_lock_one();

    @Message
    String extra_lock_waiting();

    @Message
    String extra_open();

    @Message
    String extra_ask();

    @Message
    String extra_asked();

    @Message
    String extra_needs_permission();

    @Message
    String extra_needs_permission_label();

    @Message
    String extra_done_looks();

    @Message
    String extra_done_looks_hint();

    @Message
    String extra_example_photo();

    @Message
    String extra_photo_remove();

    @Message
    String extra_photo_replace();

    @Message
    String extra_allow();

    @Message
    String extra_not_today();

    @Message
    String approvals_requests();

    @Message
    String error_extra_duties_open();

    @Message
    String error_extra_one_at_a_time();

    @Message
    String error_extra_waiting();

    @Message
    String error_extra_ask_first();

    @Message
    String extra_request_push_title(String name);

    @Message
    String task_points(int count);

    @Message
    String task_points_earned();
}
