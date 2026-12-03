package com.agilepixel.tsundoku.ui.account

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.agilepixel.tsundoku.R
import com.agilepixel.tsundoku.auth.AuthMessage
import com.agilepixel.tsundoku.auth.SignedInUser
import com.agilepixel.tsundoku.core.related.ReviewService
import com.agilepixel.tsundoku.ui.finished.labelRes
import com.agilepixel.tsundoku.ui.theme.TsundokuTheme
import com.agilepixel.tsundoku.ui.welcome.textRes

/** The "You" tab: who is signed in, reminders, review sites, sign-out and account deletion. */
@Composable
fun AccountScreen(
  user: SignedInUser,
  busy: Boolean,
  message: AuthMessage?,
  reviewSites: Set<ReviewService>,
  onToggleReviewSite: (ReviewService, Boolean) -> Unit,
  remindersOn: Boolean,
  onSetReminders: (Boolean) -> Unit,
  onSignOut: () -> Unit,
  onDeleteAccount: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var confirmingDelete by rememberSaveable { mutableStateOf(false) }

  Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
    Column(
      modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Spacer(Modifier.height(24.dp))
      Text(stringResource(R.string.account_title), style = MaterialTheme.typography.headlineLarge)
      Text(
        text = stringResource(R.string.account_signed_in_as, user.displayName ?: user.email ?: ""),
        style = MaterialTheme.typography.bodyLarge,
      )
      Text(
        text = stringResource(R.string.account_coming_soon),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      RemindersSetting(remindersOn, onSetReminders)

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.account_review_heading), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.account_review_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ReviewService.entries.forEach { service ->
          Row(
            Modifier.fillMaxWidth().toggleable(value = service in reviewSites, role = Role.Switch) { onToggleReviewSite(service, it) }.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(stringResource(service.labelRes()), style = MaterialTheme.typography.bodyLarge)
            Switch(checked = service in reviewSites, onCheckedChange = null)
          }
        }
      }

      Spacer(Modifier.weight(1f))

      if (message != null) {
        Text(
          text = stringResource(message.textRes()),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
          modifier =
            Modifier.fillMaxWidth()
              .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(12.dp))
              .padding(16.dp),
        )
      }
      OutlinedButton(
        onClick = onSignOut,
        enabled = !busy,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
      ) {
        Text(stringResource(R.string.account_sign_out), style = MaterialTheme.typography.labelLarge)
      }
      TextButton(
        onClick = { confirmingDelete = true },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
      ) {
        Text(stringResource(R.string.account_delete), style = MaterialTheme.typography.labelLarge)
      }
    }
  }

  if (confirmingDelete) {
    AlertDialog(
      onDismissRequest = { confirmingDelete = false },
      title = { Text(stringResource(R.string.account_delete_title)) },
      text = { Text(stringResource(R.string.account_delete_body)) },
      confirmButton = {
        TextButton(
          onClick = {
            confirmingDelete = false
            onDeleteAccount()
          }
        ) {
          Text(stringResource(R.string.account_delete_confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(R.string.action_cancel)) }
      },
    )
  }
}

/**
 * The reminders switch. Switching it on asks the phone for permission to show notifications
 * (needed from Android 13); if that is refused the switch stays off and a line explains why. The
 * same line shows if notifications are later turned off in the phone's settings, since reminders
 * that are on could then never appear.
 */
@Composable
private fun RemindersSetting(remindersOn: Boolean, onSetReminders: (Boolean) -> Unit) {
  val context = LocalContext.current
  var refused by rememberSaveable { mutableStateOf(false) }
  var allowed by remember { mutableStateOf(notificationsAllowed(context)) }
  // The phone's settings can change while the app is away, so look again each time it returns.
  LifecycleResumeEffect(Unit) {
    allowed = notificationsAllowed(context)
    onPauseOrDispose {}
  }
  val askPermission =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      refused = !granted
      allowed = granted
      if (granted) onSetReminders(true)
    }
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      Modifier.fillMaxWidth()
        .toggleable(value = remindersOn, role = Role.Switch) { wanted ->
          when {
            !wanted -> {
              refused = false
              onSetReminders(false)
            }
            notificationsAllowed(context) -> onSetReminders(true)
            else -> askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
          }
        }
        .heightIn(min = 48.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(stringResource(R.string.reminder_setting), style = MaterialTheme.typography.titleLarge)
      Switch(checked = remindersOn, onCheckedChange = null)
    }
    Text(
      stringResource(if (refused || (remindersOn && !allowed)) R.string.reminder_permission_needed else R.string.reminder_setting_hint),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

private fun notificationsAllowed(context: Context) =
  Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

@Preview(name = "Account, light", showBackground = true)
@Preview(name = "Account, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AccountPreview() {
  TsundokuTheme {
    AccountScreen(
      user = SignedInUser(uid = "u1", displayName = "Ada Reader", email = "ada@example.com"),
      busy = false,
      message = null,
      reviewSites = setOf(ReviewService.Goodreads),
      onToggleReviewSite = { _, _ -> },
      remindersOn = true,
      onSetReminders = {},
      onSignOut = {},
      onDeleteAccount = {},
    )
  }
}
