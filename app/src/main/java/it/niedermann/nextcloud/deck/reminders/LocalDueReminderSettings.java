package it.niedermann.nextcloud.deck.reminders;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;

import it.niedermann.nextcloud.deck.DeckLog;
import it.niedermann.nextcloud.deck.R;
import it.niedermann.nextcloud.deck.ui.theme.ThemedSwitchPreference;

/**
 * Fork feature: binds the local due reminder preferences of the settings screen.
 * <p>
 * Kept out of the upstream {@code SettingsFragment}, so that the fragment only needs a single call and upstream
 * changes to it stay clean merges.
 */
public final class LocalDueReminderSettings implements DefaultLifecycleObserver {

    @NonNull
    private final PreferenceFragmentCompat fragment;
    @Nullable
    private final ThemedSwitchPreference enabledPref;
    @Nullable
    private final Preference exactAlarmPref;
    @Nullable
    private final Preference fullScreenPref;

    private LocalDueReminderSettings(@NonNull PreferenceFragmentCompat fragment) {
        this.fragment = fragment;
        this.enabledPref = fragment.findPreference(fragment.getString(R.string.pref_key_local_due_reminders));
        this.exactAlarmPref = fragment.findPreference(fragment.getString(R.string.pref_key_local_due_reminders_exact_alarm));
        this.fullScreenPref = fragment.findPreference(fragment.getString(R.string.pref_key_local_due_reminders_full_screen));
    }

    /**
     * Call from {@link PreferenceFragmentCompat#onCreatePreferences} after the preferences have been inflated.
     */
    public static void bind(@NonNull PreferenceFragmentCompat fragment, @ColorInt int color) {
        final var settings = new LocalDueReminderSettings(fragment);
        settings.setUp(color);
        fragment.getLifecycle().addObserver(settings);
    }

    private void setUp(@ColorInt int color) {
        if (enabledPref != null) {
            enabledPref.applyTheme(color);
            enabledPref.setOnPreferenceChangeListener((Preference preference, Object newValue) -> {
                final boolean enabled = Boolean.TRUE.equals(newValue);
                if (enabled) {
                    requestNotificationPermissionIfNeeded();
                }
                DueReminderScheduler.setEnabledAndReconcile(fragment.requireContext(), enabled);
                updateAccessPreferences(enabled);
                return true;
            });
        } else {
            DeckLog.error("Could not find preference with key", fragment.getString(R.string.pref_key_local_due_reminders));
        }

        if (exactAlarmPref != null) {
            exactAlarmPref.setVisible(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S);
            exactAlarmPref.setOnPreferenceClickListener(preference -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    fragment.startActivity(DueReminderScheduler.createExactAlarmSettingsIntent(fragment.requireContext()));
                }
                return true;
            });
        }

        if (fullScreenPref != null) {
            fullScreenPref.setVisible(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE);
            fullScreenPref.setOnPreferenceClickListener(preference -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    final Intent intent = new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                            .setData(Uri.fromParts("package", fragment.requireContext().getPackageName(), null));
                    fragment.startActivity(intent);
                }
                return true;
            });
        }
        updateAccessPreferences();
    }

    @Override
    public void onResume(@NonNull LifecycleOwner owner) {
        // The user may have changed the access in the Android settings in the meantime
        updateAccessPreferences();
    }

    private void updateAccessPreferences() {
        updateAccessPreferences(DueReminderScheduler.isEnabled(fragment.requireContext()));
    }

    private void updateAccessPreferences(boolean remindersEnabled) {
        if (exactAlarmPref != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            exactAlarmPref.setEnabled(remindersEnabled);
            exactAlarmPref.setSummary(DueReminderScheduler.canScheduleExactAlarms(fragment.requireContext())
                    ? R.string.settings_local_due_reminders_exact_alarm_allowed
                    : R.string.settings_local_due_reminders_exact_alarm_denied);
        }

        if (fullScreenPref != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            fullScreenPref.setEnabled(remindersEnabled);
            fullScreenPref.setSummary(DueReminderScheduler.canUseFullScreenIntent(fragment.requireContext())
                    ? R.string.settings_local_due_reminders_full_screen_allowed
                    : R.string.settings_local_due_reminders_full_screen_denied);
        }
    }

    @SuppressWarnings("deprecation")
    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(fragment.requireContext(), Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            fragment.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 0);
        }
    }
}
