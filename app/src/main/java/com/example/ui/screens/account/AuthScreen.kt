package com.example.ui.screens.account

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.i18n.LocalAnimoraStrings
import com.example.ui.components.AnimoraLogo
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AnimoraBrandViolet
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess

private enum class EmailAuthMode {
  SIGN_IN,
  SIGN_UP,
  FORGOT_PASSWORD,
}

@Composable
fun AuthScreen(
  viewModel: AccountViewModel,
  onAuthSuccess: () -> Unit,
  onBack: (() -> Unit)? = null,
) {
  val strings = LocalAnimoraStrings.current
  val context = LocalContext.current
  val uiState by viewModel.authUiState.collectAsStateWithLifecycle()
  val currentProfile by viewModel.currentProfile.collectAsStateWithLifecycle()

  var mode by remember { mutableStateOf(EmailAuthMode.SIGN_IN) }
  var email by remember { mutableStateOf("") }
  var username by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var confirmPassword by remember { mutableStateOf("") }
  var passwordVisible by remember { mutableStateOf(false) }

  LaunchedEffect(currentProfile) {
    if (currentProfile != null && uiState.pendingRecoveryAccessToken == null) {
      onAuthSuccess()
    }
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(
          Brush.verticalGradient(
            listOf(
              AnimoraBrandViolet.copy(alpha = 0.18f),
              MaterialTheme.colorScheme.background,
              MaterialTheme.colorScheme.background,
            )
          )
        )
        .statusBarsPadding()
        .navigationBarsPadding()
  ) {
    if (onBack != null) {
      IconButton(
        onClick = onBack,
        modifier = Modifier.align(Alignment.TopStart).padding(12.dp).size(48.dp),
      ) {
        Icon(
          Icons.AutoMirrored.Rounded.ArrowBack,
          contentDescription = "Back",
          tint = MaterialTheme.colorScheme.onBackground,
        )
      }
    }

    Column(
      modifier =
        Modifier.fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp, vertical = 48.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      AnimoraLogo(iconSize = 58.dp, showWordmark = true)
      Spacer(modifier = Modifier.height(22.dp))

      Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
      ) {
        Column(
          modifier = Modifier.padding(22.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Text(
            text = strings.googleAuthTitle,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
          )
          Text(
            text = strings.googleAuthSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )

          uiState.errorMessage?.let { err ->
            Surface(
              color = CrimsonError.copy(alpha = 0.14f),
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, CrimsonError.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = err,
                color = CrimsonError,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(12.dp),
              )
            }
          }

          uiState.infoMessage?.let { info ->
            Surface(
              color = EmeraldSuccess.copy(alpha = 0.14f),
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.45f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                text = info,
                color = EmeraldSuccess,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(12.dp),
              )
            }
          }

          // Deep-linked password recovery token state
          if (uiState.pendingRecoveryAccessToken != null) {
            Text(
              text = strings.setNewPasswordTitle,
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            OutlinedTextField(
              value = password,
              onValueChange = { password = it },
              label = { Text(strings.passwordLabel) },
              leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
              visualTransformation =
                if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                  Icon(
                    if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = null,
                  )
                }
              },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("recovery_new_password_input"),
            )
            OutlinedTextField(
              value = confirmPassword,
              onValueChange = { confirmPassword = it },
              label = { Text(strings.confirmPasswordLabel) },
              leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
              visualTransformation =
                if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            Button(
              onClick = { viewModel.completePasswordRecovery(password, confirmPassword) },
              enabled = !uiState.isLoading,
              modifier = Modifier.fillMaxWidth().height(50.dp),
              colors = ButtonDefaults.buttonColors(containerColor = AnimoraBrandViolet),
              shape = RoundedCornerShape(14.dp),
            ) {
              Text(strings.updatePasswordAction, fontWeight = FontWeight.Bold)
            }
            return@Column
          }

          // Verification pending card
          val pendingEmail = uiState.verificationPendingEmail
          if (pendingEmail != null) {
            Surface(
              color = ElectricBlue.copy(alpha = 0.10f),
              shape = RoundedCornerShape(16.dp),
              border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.35f)),
              modifier = Modifier.fillMaxWidth().testTag("verification_pending_card"),
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  Icons.Rounded.MarkEmailRead,
                  contentDescription = null,
                  tint = ElectricBlue,
                  modifier = Modifier.size(36.dp),
                )
                Text(
                  text = strings.verificationPendingTitle,
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  text = "${strings.verificationPendingBody}\n($pendingEmail)",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                )
                OutlinedButton(
                  onClick = {
                    viewModel.resendVerificationEmail(pendingEmail, strings.resetEmailSentMessage)
                  },
                  enabled = !uiState.isLoading,
                ) {
                  Text(strings.resendVerificationAction)
                }
                TextButton(onClick = { viewModel.dismissVerificationPending() }) {
                  Text(strings.emailSignInTab)
                }
              }
            }
            return@Column
          }

          // 1. Google Sign-In Button First (Fastest one-tap entry)
          Button(
            onClick = {
              viewModel.signInWithGoogle(
                activityContext = context,
                onLaunchBrowserOAuth = { url ->
                  runCatching {
                    val oauthIntent =
                      Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                        putExtras(
                          android.os.Bundle().apply {
                            putBinder("android.support.customtabs.extra.SESSION", null)
                          }
                        )
                        putExtra("android.support.customtabs.extra.TOOLBAR_COLOR", 0xFF0A0A0F.toInt())
                        addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
                      }
                    context.startActivity(oauthIntent)
                  }.onFailure { err ->
                    viewModel.reportAuthError(
                      err.localizedMessage ?: "No browser available for Google Sign-In"
                    )
                  }
                },
                onSuccess = onAuthSuccess,
              )
            },
            enabled = !uiState.isLoading,
            modifier =
              Modifier.fillMaxWidth()
                .height(52.dp)
                .testTag("google_sign_in_button"),
            colors =
              ButtonDefaults.buttonColors(
                containerColor = Color.White,
                contentColor = Color(0xFF111827),
              ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(16.dp),
          ) {
            if (uiState.isLoading) {
              CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = AnimoraBrandViolet,
                strokeWidth = 2.5.dp,
              )
            } else {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
              ) {
                GoogleGMark(modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                  text = strings.continueWithGoogle,
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
              }
            }
          }

          // 2. Visible OR Divider
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            HorizontalDivider(
              modifier = Modifier.weight(1f),
              color = MaterialTheme.colorScheme.outline,
            )
            Text(
              text = strings.orDividerLabel,
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(
              modifier = Modifier.weight(1f),
              color = MaterialTheme.colorScheme.outline,
            )
          }

          // 3. Mode selector tabs (Sign In / Create Account)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FilterChip(
              selected = mode == EmailAuthMode.SIGN_IN,
              onClick = {
                mode = EmailAuthMode.SIGN_IN
                viewModel.clearAuthError()
              },
              label = { Text(strings.emailSignInTab) },
              modifier = Modifier.weight(1f).testTag("auth_tab_signin"),
            )
            FilterChip(
              selected = mode == EmailAuthMode.SIGN_UP,
              onClick = {
                mode = EmailAuthMode.SIGN_UP
                viewModel.clearAuthError()
              },
              label = { Text(strings.emailSignUpTab) },
              modifier = Modifier.weight(1f).testTag("auth_tab_signup"),
            )
          }

          if (mode == EmailAuthMode.SIGN_UP) {
            OutlinedTextField(
              value = username,
              onValueChange = { username = it },
              label = { Text(strings.usernameLabel) },
              leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("auth_username_input"),
            )
          }

          OutlinedTextField(
            value = email,
            onValueChange = { email = it },
            label = { Text(strings.emailAddressLabel) },
            leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("auth_email_input"),
          )

          if (mode != EmailAuthMode.FORGOT_PASSWORD) {
            OutlinedTextField(
              value = password,
              onValueChange = { password = it },
              label = { Text(strings.passwordLabel) },
              leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
              visualTransformation =
                if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                  Icon(
                    if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = null,
                  )
                }
              },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("auth_password_input"),
            )
          }

          if (mode == EmailAuthMode.SIGN_UP) {
            val strength = computePasswordStrength(password)
            if (password.isNotEmpty()) {
              Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                LinearProgressIndicator(
                  progress = { strength },
                  modifier = Modifier.fillMaxWidth().height(5.dp),
                  color =
                    when {
                      strength >= 0.8f -> EmeraldSuccess
                      strength >= 0.5f -> AmberGold
                      else -> CrimsonError
                    },
                )
                Text(
                  text =
                    when {
                      strength >= 0.8f -> strings.passwordStrongLabel
                      strength >= 0.5f -> strings.passwordFairLabel
                      else -> strings.passwordWeakLabel
                    },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }

            OutlinedTextField(
              value = confirmPassword,
              onValueChange = { confirmPassword = it },
              label = { Text(strings.confirmPasswordLabel) },
              leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
              visualTransformation =
                if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("auth_confirm_password_input"),
            )
          }

          when (mode) {
            EmailAuthMode.SIGN_IN -> {
              Button(
                onClick = { viewModel.signInWithEmail(email, password, onSuccess = onAuthSuccess) },
                enabled = !uiState.isLoading,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("email_signin_button"),
                colors = ButtonDefaults.buttonColors(containerColor = AnimoraBrandViolet),
                shape = RoundedCornerShape(14.dp),
              ) {
                Text(strings.signInAction, fontWeight = FontWeight.Bold)
              }
              TextButton(
                onClick = {
                  mode = EmailAuthMode.FORGOT_PASSWORD
                  viewModel.clearAuthError()
                },
                modifier = Modifier.testTag("forgot_password_button"),
              ) {
                Text(strings.forgotPasswordAction, color = MaterialTheme.colorScheme.primary)
              }
            }
            EmailAuthMode.SIGN_UP -> {
              Button(
                onClick = {
                  viewModel.signUpWithEmail(
                    email = email,
                    password = password,
                    confirmPassword = confirmPassword,
                    username = username,
                    onSuccess = onAuthSuccess,
                  )
                },
                enabled = !uiState.isLoading,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("email_signup_button"),
                colors = ButtonDefaults.buttonColors(containerColor = AnimoraBrandViolet),
                shape = RoundedCornerShape(14.dp),
              ) {
                Text(strings.createAccountAction, fontWeight = FontWeight.Bold)
              }
            }
            EmailAuthMode.FORGOT_PASSWORD -> {
              Text(
                text = strings.resetPasswordTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Button(
                onClick = {
                  viewModel.requestPasswordReset(email, strings.resetEmailSentMessage)
                },
                enabled = !uiState.isLoading,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("send_reset_button"),
                colors = ButtonDefaults.buttonColors(containerColor = AnimoraBrandViolet),
                shape = RoundedCornerShape(14.dp),
              ) {
                Text(strings.sendResetLinkAction, fontWeight = FontWeight.Bold)
              }
              TextButton(onClick = { mode = EmailAuthMode.SIGN_IN }) {
                Text(strings.cancelButton)
              }
            }
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              Icons.Rounded.VerifiedUser,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp),
            )
            Text(
              text = strings.googleAuthVerifiedNote,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

private fun computePasswordStrength(password: String): Float {
  if (password.isEmpty()) return 0f
  var score = 0.25f
  if (password.length >= 8) score += 0.25f
  if (password.any { it.isDigit() } && password.any { it.isLetter() }) score += 0.25f
  if (password.any { !it.isLetterOrDigit() } || password.length >= 12) score += 0.25f
  return score.coerceIn(0f, 1f)
}

@Composable
private fun GoogleGMark(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val strokeWidth = size.minDimension * 0.20f
    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
    val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)

    drawArc(
      color = Color(0xFFEA4335),
      startAngle = -145f,
      sweepAngle = 100f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
    )
    drawArc(
      color = Color(0xFFFBBC05),
      startAngle = 145f,
      sweepAngle = 70f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
    )
    drawArc(
      color = Color(0xFF34A853),
      startAngle = 45f,
      sweepAngle = 100f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
    )
    drawArc(
      color = Color(0xFF4285F4),
      startAngle = -5f,
      sweepAngle = 55f,
      useCenter = false,
      topLeft = topLeft,
      size = arcSize,
      style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
    )
    drawLine(
      color = Color(0xFF4285F4),
      start = Offset(size.width * 0.52f, size.height * 0.5f),
      end = Offset(size.width * 0.92f, size.height * 0.5f),
      strokeWidth = strokeWidth,
    )
  }
}
