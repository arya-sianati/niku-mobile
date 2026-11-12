package com.niku.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.niku.app.model.AcademicTask
import com.niku.app.model.AppearanceMode
import com.niku.app.model.BrightspaceSubmissionStatus
import com.niku.app.model.CourseColorToken
import com.niku.app.model.TaskKind
import com.niku.app.ui.theme.LocalReducedMotion
import com.niku.app.ui.theme.NikuIcons
import com.niku.app.ui.theme.accessibleInk
import com.niku.app.ui.theme.softTint
import com.niku.app.ui.theme.toColor
import com.niku.app.util.DateMath

@Composable
fun rememberIsDarkTheme(appearanceMode: AppearanceMode): Boolean {
    return when (appearanceMode) {
        AppearanceMode.SYSTEM -> isSystemInDarkTheme()
        AppearanceMode.LIGHT -> false
        AppearanceMode.DARK -> true
    }
}

@Composable
fun DemoBadgeChip(
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.semantics { contentDescription = label },
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            maxLines = 1
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics { heading() },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun GroupedSectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

@Composable
fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 16.dp),
        thickness = 0.75.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
fun CourseColorDot(
    colorToken: CourseColorToken,
    size: Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colorToken.toColor())
    )
}

@Composable
fun CourseBadgePill(
    label: String,
    colorToken: CourseColorToken,
    isDark: Boolean,
    greyed: Boolean = false
) {
    val bg = if (greyed) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        colorToken.softTint(isDark)
    }
    val fg = if (greyed) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        colorToken.accessibleInk(isDark)
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}

@Composable
fun TaskKindBadge(
    kind: TaskKind,
    greyed: Boolean = false
) {
    val containerColor = if (greyed) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        when (kind) {
            TaskKind.EXAM -> MaterialTheme.colorScheme.errorContainer
            TaskKind.PROJECT -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.secondaryContainer
        }
    }
    val contentColor = if (greyed) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        when (kind) {
            TaskKind.EXAM -> MaterialTheme.colorScheme.onErrorContainer
            TaskKind.PROJECT -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSecondaryContainer
        }
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = containerColor
    ) {
        Text(
            text = kind.displayLabel,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}

@Composable
fun BrightspaceStatusPill(status: BrightspaceSubmissionStatus) {
    if (status == BrightspaceSubmissionStatus.NONE || status == BrightspaceSubmissionStatus.NOT_SUBMITTED) {
        return
    }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
    val (bg, fg) = when (status) {
        BrightspaceSubmissionStatus.GRADED -> if (isDark) {
            Color(0xFF064E3B) to Color(0xFF6EE7B7)
        } else {
            Color(0xFFD1FAE5) to Color(0xFF065F46)
        }
        BrightspaceSubmissionStatus.SUBMITTED -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        BrightspaceSubmissionStatus.DRAFT_SAVED -> if (isDark) {
            Color(0xFF78350F) to Color(0xFFFDE68A)
        } else {
            Color(0xFFFEF3C7) to Color(0xFF92400E)
        }
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg
    ) {
        Text(
            text = status.displayLabel,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            maxLines = 1
        )
    }
}

@Composable
fun ManualCheckButton(
    checked: Boolean,
    accentColor: Color,
    contentDescriptionText: String,
    onToggle: () -> Unit
) {
    val reducedMotion = LocalReducedMotion.current
    val tint by animateColorAsState(
        targetValue = if (checked) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = if (reducedMotion) 0 else 150),
        label = "checkTint"
    )
    IconButton(
        onClick = onToggle,
        modifier = Modifier.size(48.dp)
    ) {
        Icon(
            imageVector = if (checked) Icons.Filled.CheckCircle else NikuIcons.RadioUnchecked,
            contentDescription = contentDescriptionText,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompactTaskRow(
    task: AcademicTask,
    courseColorToken: CourseColorToken,
    courseLabel: String,
    isDark: Boolean,
    isManuallyCompleted: Boolean,
    brightspaceStatus: BrightspaceSubmissionStatus,
    nowMillis: Long,
    greyOutIfFinished: Boolean = true,
    showCompletionToggle: Boolean = true,
    onToggleManualComplete: () -> Unit = {},
    onClick: () -> Unit
) {
    val isFinished = isManuallyCompleted || brightspaceStatus.isSubmittedOrGraded
    val isOverdue = !isFinished && task.dueAtMillis < nowMillis
    val muted = greyOutIfFinished && isFinished
    val accentColor = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else courseColorToken.toColor()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clickable(onClick = onClick)
            .alpha(if (muted) 0.62f else 1f)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .padding(vertical = 2.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(accentColor)
        )
        if (showCompletionToggle) {
            Spacer(modifier = Modifier.width(6.dp))
            ManualCheckButton(
                checked = isManuallyCompleted,
                accentColor = courseColorToken.accessibleInk(isDark),
                contentDescriptionText = if (isManuallyCompleted) {
                    "Mark ${task.title} incomplete on personal checklist"
                } else {
                    "Mark ${task.title} complete on personal checklist"
                },
                onToggle = onToggleManualComplete
            )
            Spacer(modifier = Modifier.width(4.dp))
        } else {
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                textDecoration = if (isFinished) TextDecoration.LineThrough else TextDecoration.None,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CourseBadgePill(
                    label = courseLabel,
                    colorToken = courseColorToken,
                    isDark = isDark,
                    greyed = muted
                )
                if (!task.isPersonal) {
                    TaskKindBadge(kind = task.kind, greyed = muted)
                    if (brightspaceStatus != BrightspaceSubmissionStatus.NOT_SUBMITTED) {
                        BrightspaceStatusPill(brightspaceStatus)
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = DateMath.formatRelativeDue(
                    dueMillis = task.dueAtMillis,
                    nowMillis = nowMillis,
                    isCompleted = isFinished
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (isOverdue) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                fontWeight = if (isOverdue) FontWeight.Medium else FontWeight.Normal
            )
        }
    }
}
