package com.example.isolation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberSignal
import com.example.ui.theme.CoralError
import com.example.ui.theme.CoralErrorContainer
import com.example.ui.theme.ElectricCobalt
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.EmeraldSuccessContainer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.OutlineDark
import com.example.ui.theme.SurfaceContainerHigh
import com.example.ui.theme.SurfaceContainerLow
import com.example.ui.theme.TealCyan

@Composable
fun AuthDiagnosticDashboardList(
    uiState: IsolationUiState,
    onLoadServiceA: (AiService) -> Unit,
    onLoadServiceB: (AiService) -> Unit,
    onLoadServiceBoth: (AiService) -> Unit,
    onInspectBoth: () -> Unit,
    onCycleCheck: (AiService, AuthCheckField) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        item(key = "auth_launcher_card") {
            AiServiceLauncherCard(
                activeA = uiState.activeServiceA,
                activeB = uiState.activeServiceB,
                isInspecting = uiState.isInspectingAuth,
                onLoadA = onLoadServiceA,
                onLoadB = onLoadServiceB,
                onLoadBoth = onLoadServiceBoth,
                onInspectBoth = onInspectBoth
            )
        }

        item(key = "live_probe_card") {
            LiveAuthProbeCard(
                probeA = uiState.lastProbeA,
                probeB = uiState.lastProbeB
            )
        }

        AiService.entries.forEach { service ->
            item(key = "service_report_${service.name}") {
                val report = uiState.authReports[service] ?: ServiceAuthReport(service)
                ServiceAuthMatrixCard(
                    report = report,
                    onCycle = { field -> onCycleCheck(service, field) }
                )
            }
        }

        item(key = "auth_log_card") {
            AuthLogTailCard(logs = uiState.logs)
        }
    }
}

@Composable
private fun AiServiceLauncherCard(
    activeA: AiService?,
    activeB: AiService?,
    isInspecting: Boolean,
    onLoadA: (AiService) -> Unit,
    onLoadB: (AiService) -> Unit,
    onLoadBoth: (AiService) -> Unit,
    onInspectBoth: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceContainerLow),
        border = BorderStroke(1.dp, OutlineDark),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = null,
                    tint = ElectricCobalt,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "TEST 2: AI WEBSITE AUTHENTICATION",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "Tap any Browser A / Browser B header above to go full-screen while typing credentials. Stock WebView User-Agent is used (zero spoofing).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            AiService.entries.forEach { service ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = service.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(68.dp)
                    )
                    OutlinedButton(
                        onClick = { onLoadA(service) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        border = BorderStroke(
                            1.dp,
                            if (activeA == service) ElectricCobalt else OutlineDark
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("load_${service.name.lowercase()}_a")
                    ) {
                        Text(
                            text = "Load A",
                            color = ElectricCobalt,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    OutlinedButton(
                        onClick = { onLoadB(service) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        border = BorderStroke(
                            1.dp,
                            if (activeB == service) TealCyan else OutlineDark
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("load_${service.name.lowercase()}_b")
                    ) {
                        Text(
                            text = "Load B",
                            color = TealCyan,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    OutlinedButton(
                        onClick = { onLoadBoth(service) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("load_${service.name.lowercase()}_both")
                    ) {
                        Text(
                            text = "Both",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            Button(
                onClick = onInspectBoth,
                enabled = !isInspecting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCobalt,
                    contentColor = Color(0xFF051937)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("inspect_auth_button")
            ) {
                if (isInspecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Color(0xFF051937)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(text = "Inspecting A & B...")
                } else {
                    Icon(imageVector = Icons.Default.FindInPage, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_inspect_auth),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveAuthProbeCard(
    probeA: AuthPageProbe?,
    probeB: AuthPageProbe?
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceContainerLow),
        border = BorderStroke(1.dp, OutlineDark),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_auth_probe_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "LIVE AUTH SNAPSHOT (COOKIE COUNT ONLY — NO SECRETS LOGGED)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ProbeSummaryRow(label = "Browser A (profile_A)", accent = ElectricCobalt, probe = probeA)
            HorizontalDivider(color = OutlineDark.copy(alpha = 0.6f))
            ProbeSummaryRow(label = "Browser B (profile_B)", accent = TealCyan, probe = probeB)

            val ua = probeA?.userAgent?.ifBlank { probeB?.userAgent.orEmpty() }.orEmpty()
            if (ua.isNotBlank()) {
                HorizontalDivider(color = OutlineDark.copy(alpha = 0.6f))
                Text(
                    text = "Stock UA: $ua",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ProbeSummaryRow(
    label: String,
    accent: Color,
    probe: AuthPageProbe?
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = accent
        )
        if (probe == null) {
            Text(
                text = "Not inspected yet — load an AI site and tap Inspect Auth Diagnostics.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (probe.probeError != null) {
            Text(
                text = "Probe error: ${probe.probeError}",
                style = MaterialTheme.typography.labelSmall,
                color = CoralError
            )
        } else {
            Text(
                text = "Host: ${probe.host.ifBlank { "(none)" }} • Title: ${probe.title.ifBlank { "(empty)" }}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Cookies: ${probe.cookieCount} | EmailForm: ${probe.hasEmailOrPasswordForm} | Composer: ${probe.hasChatComposer}",
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (probe.hasDisallowedUserAgent) {
                Text(
                    text = "BLOCKED: Google OAuth 403 disallowed_useragent detected",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = CoralError
                )
            }
            if (probe.hasBotChallenge) {
                Text(
                    text = "CHALLENGE: Cloudflare / bot verification detected",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = AmberSignal
                )
            }
        }
    }
}

@Composable
private fun ServiceAuthMatrixCard(
    report: ServiceAuthReport,
    onCycle: (AuthCheckField) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceContainerLow),
        border = BorderStroke(1.dp, OutlineDark),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("auth_matrix_${report.service.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${report.service.displayName} (${report.service.hostHint})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Tap badge to update",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AuthCheckRow("Loads inside WebView", report.pageLoaded) { onCycle(AuthCheckField.PAGE_LOADED) }
            AuthCheckRow("Google OAuth sign-in", report.googleOAuth) { onCycle(AuthCheckField.GOOGLE_OAUTH) }
            AuthCheckRow("Email / Password login", report.emailPasswordLogin) { onCycle(AuthCheckField.EMAIL_PASSWORD) }
            AuthCheckRow("Passkey & 2FA flow", report.passkeyAnd2fa) { onCycle(AuthCheckField.PASSKEY_2FA) }
            AuthCheckRow("Independent in A & B", report.dualProfileIndependent) { onCycle(AuthCheckField.DUAL_PROFILE) }
            AuthCheckRow("Survives app restart", report.survivesRestart) { onCycle(AuthCheckField.SURVIVES_RESTART) }

            if (report.detectedBlockers.isNotEmpty()) {
                Surface(
                    color = CoralErrorContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = CoralError,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Observed Errors / Blockers",
                                style = MaterialTheme.typography.labelMedium,
                                color = CoralError
                            )
                        }
                        report.detectedBlockers.forEach { blocker ->
                            Text(
                                text = "• $blocker",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = CoralError
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthCheckRow(
    label: String,
    status: AuthCheckStatus,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        AuthStatusPill(status = status)
    }
}

@Composable
private fun AuthStatusPill(status: AuthCheckStatus) {
    val (bg, fg) = when (status) {
        AuthCheckStatus.PASS -> EmeraldSuccessContainer to EmeraldSuccess
        AuthCheckStatus.PARTIAL -> AmberContainer to AmberSignal
        AuthCheckStatus.BLOCKED, AuthCheckStatus.FAIL -> CoralErrorContainer to CoralError
        AuthCheckStatus.NOT_TESTED -> SurfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f))
    ) {
        Text(
            text = status.displayText,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun AuthLogTailCard(logs: List<String>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceContainerLow),
        border = BorderStroke(1.dp, OutlineDark),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "AUTH & WEBVIEW LOG (${logs.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            logs.asReversed().take(20).forEach { entry ->
                Text(
                    text = entry,
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
