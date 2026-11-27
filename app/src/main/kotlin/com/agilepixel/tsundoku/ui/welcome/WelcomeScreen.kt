package com.agilepixel.tsundoku.ui.welcome

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.agilepixel.tsundoku.R
import com.agilepixel.tsundoku.auth.AuthMessage
import com.agilepixel.tsundoku.ui.theme.TsundokuTheme

/** The first thing a new reader sees. Nothing else in the app is reachable until they sign in. */
@Composable
fun WelcomeScreen(
  busy: Boolean,
  message: AuthMessage?,
  onContinueWithGoogle: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
    Column(
      modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
      Spacer(Modifier.height(24.dp))
      Bookmark()
      Text(
        text = stringResource(R.string.app_name),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Text(
        text = stringResource(R.string.welcome_title),
        style = MaterialTheme.typography.headlineLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = stringResource(R.string.welcome_body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Point(stringResource(R.string.welcome_points_pace))
        Point(stringResource(R.string.welcome_points_adapts))
        Point(stringResource(R.string.welcome_points_shelf))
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
      Button(
        onClick = onContinueWithGoogle,
        enabled = !busy,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
      ) {
        Text(stringResource(R.string.welcome_continue_google), style = MaterialTheme.typography.labelLarge)
      }
      Text(
        text = stringResource(R.string.welcome_why_sign_in),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** The bookmark motif from the progress bar, used here as the app's mark. */
@Composable
private fun Bookmark() {
  Box(
    modifier =
      Modifier.width(28.dp)
        .height(44.dp)
        .background(MaterialTheme.colorScheme.secondary, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
  )
}

@Composable
private fun Point(text: String) {
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
  }
}

internal fun AuthMessage.textRes(): Int =
  when (this) {
    AuthMessage.SignInFailed -> R.string.auth_message_sign_in_failed
    AuthMessage.NoGoogleAccount -> R.string.auth_message_no_google_account
    AuthMessage.DeleteFailed -> R.string.auth_message_delete_failed
  }

@Preview(name = "Welcome, light", showBackground = true)
@Preview(name = "Welcome, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WelcomePreview() {
  TsundokuTheme { WelcomeScreen(busy = false, message = null, onContinueWithGoogle = {}) }
}

@Preview(name = "Welcome with message, light", showBackground = true)
@Preview(name = "Welcome with message, dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WelcomeMessagePreview() {
  TsundokuTheme { WelcomeScreen(busy = false, message = AuthMessage.SignInFailed, onContinueWithGoogle = {}) }
}
