package com.example.ui.screens.admin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.provider.addons.AddonHealthStatus
import com.example.core.provider.addons.AddonLiveTestReport
import com.example.core.provider.addons.AddonRuntimeState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldSuccess
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminManagedAddonsCard(
  addons: List<AddonRuntimeState>,
  testingSlotIds: Set<String>,
  isTestingAll: Boolean,
  lastLiveTestReport: AddonLiveTestReport?,
  isRunningLiveTest: Boolean,
  onSaveAddonConfig: (slotId: String, manifestUrl: String, enabled: Boolean, nativeAlias: String) -> Unit,
  onResetAddonDefault: (slotId: String) -> Unit,
  onTestSingleAddon: (slotId: String) -> Unit,
  onTestAllAddons: () -> Unit,
  onRunLiveLookupTest: (sampleTitle: String) -> Unit,
) {
  val fmt = remember { SimpleDateFormat("MM/dd HH:mm", Locale.getDefault()) }
  var testAnimeTitle by remember { mutableStateOf("Attack on Titan") }
  var expandedSlotId by remember { mutableStateOf<String?>(null) }

  val onlineCount = addons.count { it.config.enabled && it.healthStatus == AddonHealthStatus.ONLINE }
  val needsConfigCount = addons.count { it.config.enabled && it.healthStatus == AddonHealthStatus.NEEDS_CONFIG }
  val enabledCount = addons.count { it.config.enabled }

  val headerColor =
    when {
      onlineCount == enabledCount && enabledCount > 0 -> EmeraldSuccess
      needsConfigCount > 0 || onlineCount > 0 -> ElectricBlue
      else -> AmberGold
    }

  Surface(
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceVariant,
    border = BorderStroke(1.dp, headerColor.copy(alpha = 0.5f)),
    modifier = Modifier.fillMaxWidth().testTag("admin_addons_management_card"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            Icons.Rounded.Extension,
            contentDescription = null,
            tint = headerColor,
            modifier = Modifier.size(22.dp),
          )
          Column {
            Text(
              "إضافات البث والبيانات المربوطة مسبقاً",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              "مربوطة تلقائياً بالتطبيق (${addons.size}) • متاحة للمشرف فقط وأسماؤها مخفية تماماً عن المشاهدين",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        AdminBadgeChip(
          text = "$onlineCount/$enabledCount متصل",
          color = headerColor,
        )
      }

      Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            Icons.Rounded.VisibilityOff,
            contentDescription = null,
            tint = ElectricBlue,
            modifier = Modifier.size(18.dp),
          )
          Text(
            "وضع الإخفاء مفعّل: تظهر المصادر للمتابعين بأسماء خوادم ANIMORA الأصلية فقط، ولا يظهر للمشاهد أي خيار لإضافة أو رؤية أسماء الإضافات.",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = onTestAllAddons,
          enabled = !isTestingAll,
          modifier = Modifier.testTag("admin_addons_test_all_button"),
        ) {
          if (isTestingAll) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
            Spacer(modifier = Modifier.width(6.dp))
          } else {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
          }
          Text("فحص حالة جميع الإضافات")
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedTextField(
          value = testAnimeTitle,
          onValueChange = { testAnimeTitle = it },
          label = { Text("اسم أنمي لاختبار الربط والترجمة") },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        OutlinedButton(
          onClick = { onRunLiveLookupTest(testAnimeTitle) },
          enabled = !isRunningLiveTest && testAnimeTitle.isNotBlank(),
          modifier = Modifier.testTag("admin_addons_live_lookup_button"),
        ) {
          if (isRunningLiveTest) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
          } else {
            Text("اختبار حي")
          }
        }
      }

      lastLiveTestReport?.let { report ->
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = EmeraldSuccess.copy(alpha = 0.1f),
          border = BorderStroke(1.dp, EmeraldSuccess.copy(alpha = 0.45f)),
          modifier = Modifier.fillMaxWidth().testTag("admin_addons_live_report_banner"),
        ) {
          Text(
            report.summaryMessageAr,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(10.dp),
          )
        }
      }

      HorizontalDivider()

      addons.forEach { state ->
        val def = state.definition
        val cfg = state.config
        val isTestingThis = def.slotId in testingSlotIds || isTestingAll
        val isExpanded = expandedSlotId == def.slotId

        val badgeColor =
          when {
            !cfg.enabled -> MaterialTheme.colorScheme.secondary
            state.healthStatus == AddonHealthStatus.ONLINE -> EmeraldSuccess
            state.healthStatus == AddonHealthStatus.NEEDS_CONFIG -> AmberGold
            state.healthStatus == AddonHealthStatus.UNREACHABLE ||
              state.healthStatus == AddonHealthStatus.ERROR -> CrimsonError
            else -> ElectricBlue
          }
        val badgeText = if (!cfg.enabled) "معطّل" else state.healthStatus.labelAr

        Surface(
          shape = RoundedCornerShape(12.dp),
          color = MaterialTheme.colorScheme.surface,
          border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f)),
          modifier = Modifier.fillMaxWidth().testTag("admin_addon_item_${def.slotId}"),
        ) {
          Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  "${def.adminTitle} (${def.slotType.labelAr})",
                  style = MaterialTheme.typography.titleSmall,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                  "الاسم المخفي للمشاهدين: «${cfg.nativeDisplayAlias}»",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                AdminBadgeChip(text = badgeText, color = badgeColor)
                Switch(
                  checked = cfg.enabled,
                  onCheckedChange = { newEnabled ->
                    onSaveAddonConfig(def.slotId, cfg.manifestUrl, newEnabled, cfg.nativeDisplayAlias)
                  },
                  modifier = Modifier.padding(start = 6.dp).testTag("admin_addon_switch_${def.slotId}"),
                )
              }
            }

            Text(
              cfg.lastCheckMessage,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val metaParts =
              buildList {
                if (cfg.detectedAddonName.isNotBlank()) {
                  add("${cfg.detectedAddonName} v${cfg.detectedVersion.ifBlank { "1.0" }}")
                }
                if (cfg.lastCheckHttpCode != null) add("HTTP ${cfg.lastCheckHttpCode}")
                if (cfg.lastCheckLatencyMs > 0L) add("${cfg.lastCheckLatencyMs}ms")
                if (cfg.lastCheckAtMs > 0L) add("آخر فحص: ${fmt.format(Date(cfg.lastCheckAtMs))}")
              }
            if (metaParts.isNotEmpty()) {
              Text(
                metaParts.joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
              )
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedButton(
                onClick = { onTestSingleAddon(def.slotId) },
                enabled = !isTestingThis,
                modifier = Modifier.testTag("admin_addon_test_${def.slotId}"),
              ) {
                if (isTestingThis) {
                  CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                  Spacer(modifier = Modifier.width(6.dp))
                }
                Text("فحص الحالة")
              }

              TextButton(
                onClick = { expandedSlotId = if (isExpanded) null else def.slotId },
                modifier = Modifier.testTag("admin_addon_edit_toggle_${def.slotId}"),
              ) {
                Icon(
                  if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.Edit,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isExpanded) "إخفاء التعديل" else "تعديل الرابط والاسم")
              }
            }

            AnimatedVisibility(visible = isExpanded) {
              var urlInput by remember(cfg.manifestUrl) { mutableStateOf(cfg.manifestUrl) }
              var aliasInput by remember(cfg.nativeDisplayAlias) { mutableStateOf(cfg.nativeDisplayAlias) }

              Column(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  def.adminDescriptionAr,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                  value = urlInput,
                  onValueChange = { urlInput = it },
                  label = { Text("رابط Manifest.json") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("admin_addon_url_input_${def.slotId}"),
                )
                OutlinedTextField(
                  value = aliasInput,
                  onValueChange = { aliasInput = it },
                  label = { Text("الاسم الظاهر للمشاهد (لإخفاء اسم الإضافة)") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth().testTag("admin_addon_alias_input_${def.slotId}"),
                )
                FlowRow(
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  Button(
                    onClick = { onSaveAddonConfig(def.slotId, urlInput, cfg.enabled, aliasInput) },
                    modifier = Modifier.testTag("admin_addon_save_${def.slotId}"),
                  ) {
                    Text("حفظ التعديلات")
                  }
                  OutlinedButton(
                    onClick = { onResetAddonDefault(def.slotId) },
                    modifier = Modifier.testTag("admin_addon_reset_${def.slotId}"),
                  ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("استعادة الافتراضي")
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
