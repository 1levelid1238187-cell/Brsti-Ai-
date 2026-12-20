package com.example.ui.components

import android.graphics.Paint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.BrstiDeepBlue
import com.example.ui.theme.BrstiRoyalBlue
import com.example.ui.theme.BrstiSkyBlue
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MenuBook
import com.example.ui.theme.LocalBrstiPalette
import com.example.ui.theme.IceBgBottom
import com.example.ui.theme.IceBgMid
import com.example.ui.theme.IceBgTop
import com.example.ui.theme.NeuRecessedBg
import com.example.ui.theme.NeuShadowDark
import com.example.ui.theme.NeuShadowLight
import com.example.ui.theme.NeuSurface
import com.example.ui.theme.NeuSurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextNavy
import com.example.ui.theme.TextSlate

enum class BrstiBottomTab {
    HOME, SCAN, YAADEIN, CHAT
}

enum class BrstiDrawerDestination(val label: String, val group: String) {
    HOME("Home", "HOME"),
    BRSTI_HOME("Brsti Ai Home", "HOME"),
    KIDS_STUDY("ছোটদের বই (Study)", "HOME"),
    AI_TOOLS("15 AI Tools", "HOME"),
    BROWSER("AI Browser", "KAAM-KAAJ"),
    MARKETS("Markets", "KAAM-KAAJ"),
    MARKETING("Marketing", "KAAM-KAAJ"),
    DOCUMENTS("Documents", "KAAM-KAAJ"),
    PHOTOS("Meri photos", "KAAM-KAAJ"),
    CODING("Website / Coding", "KAAM-KAAJ"),
    TERMINAL("Terminal", "KAAM-KAAJ"),
    ACCESSIBILITY("Accessibility", "KAAM-KAAJ"),
    SETTINGS("Settings", "SYSTEM"),
    RULES("Brsti ke rules", "SYSTEM"),
    PC_PHONE("PC ⇄ Phone", "SYSTEM"),
    PRIVACY("Privacy Policy", "AUR"),
    ABOUT("About", "AUR"),
    UPGRADE("Upgrade", "AUR"),
    NOTIFICATIONS("Notifications", "AUR"),
    ADMIN_APP_BUILDER("App & APK Studio", "ADMIN")
}

@Composable
fun Modifier.neuRaised(
    cornerRadius: Dp = 24.dp,
    elevation: Dp = 8.dp,
    backgroundColor: Color = NeuSurface
): Modifier {
    val palette = LocalBrstiPalette.current
    val resolvedBg = if (!palette.isDark) {
        backgroundColor
    } else {
        when (backgroundColor) {
            NeuSurface -> palette.surface
            NeuSurfaceElevated -> palette.surfaceElevated
            NeuRecessedBg -> palette.recessedBg
            else -> backgroundColor
        }
    }
    val lightShadow = palette.shadowLight
    val darkShadow = palette.shadowDark
    val borderColor = if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.72f)
    return this
        .drawBehind {
            val radiusPx = cornerRadius.toPx()
            val offsetPx = (elevation.toPx() * 0.58f)
            val blurPx = elevation.toPx() * 1.45f
            drawIntoCanvas { canvas ->
                val lightPaint = Paint().apply {
                    isAntiAlias = true
                    color = resolvedBg.toArgb()
                    setShadowLayer(
                        blurPx,
                        -offsetPx,
                        -offsetPx,
                        lightShadow.copy(alpha = if (palette.isDark) 0.35f else 0.92f).toArgb()
                    )
                }
                val darkPaint = Paint().apply {
                    isAntiAlias = true
                    color = resolvedBg.toArgb()
                    setShadowLayer(
                        blurPx,
                        offsetPx,
                        offsetPx,
                        darkShadow.copy(alpha = if (palette.isDark) 0.75f else 0.58f).toArgb()
                    )
                }
                canvas.nativeCanvas.drawRoundRect(
                    0f, 0f, size.width, size.height, radiusPx, radiusPx, darkPaint
                )
                canvas.nativeCanvas.drawRoundRect(
                    0f, 0f, size.width, size.height, radiusPx, radiusPx, lightPaint
                )
            }
        }
        .clip(RoundedCornerShape(cornerRadius))
        .background(resolvedBg)
        .border(1.dp, borderColor, RoundedCornerShape(cornerRadius))
}

@Composable
fun Modifier.neuInset(
    cornerRadius: Dp = 20.dp,
    backgroundColor: Color = NeuRecessedBg
): Modifier {
    val palette = LocalBrstiPalette.current
    val resolvedBg = if (!palette.isDark) {
        backgroundColor
    } else {
        when (backgroundColor) {
            NeuRecessedBg -> palette.recessedBg
            NeuSurface -> palette.surface
            NeuSurfaceElevated -> palette.surfaceElevated
            else -> backgroundColor
        }
    }
    val darkShadow = palette.shadowDark
    val lightBorder = if (palette.isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.78f)
    return this
        .clip(RoundedCornerShape(cornerRadius))
        .background(resolvedBg)
        .drawBehind {
            val r = cornerRadius.toPx()
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        darkShadow.copy(alpha = if (palette.isDark) 0.70f else 0.42f),
                        Color.Transparent,
                        lightBorder
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width, size.height)
                ),
                cornerRadius = CornerRadius(r, r),
                style = Stroke(width = 3.dp.toPx())
            )
        }
}

@Composable
fun BrstiScreenBackground(
    rainbowActiveBorder: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalBrstiPalette.current
    val infinite = rememberInfiniteTransition(label = "edge_glow")
    val shift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "edge_shift"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.bgTop, palette.bgMid, palette.bgBottom)
                )
            )
    ) {
        content()
        if (rainbowActiveBorder) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val colors = listOf(
                            Color(0xFF4BA8FF).copy(alpha = 0.72f),
                            Color(0xFFFF66B3).copy(alpha = 0.65f),
                            Color(0xFFFFB84D).copy(alpha = 0.62f),
                            Color(0xFF56E39F).copy(alpha = 0.65f),
                            Color(0xFF4BA8FF).copy(alpha = 0.72f)
                        )
                        val offset = shift * size.height
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                colors = colors,
                                start = Offset(0f, offset * 0.2f),
                                end = Offset(size.width, size.height - offset * 0.2f)
                            ),
                            cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                            style = Stroke(width = 4.5.dp.toPx())
                        )
                    }
            )
        }
    }
}

@Composable
fun NeuCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalBrstiPalette.current.textPrimary,
    badgeCount: Int = 0
) {
    val palette = LocalBrstiPalette.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .neuRaised(cornerRadius = 24.dp, elevation = 7.dp, backgroundColor = palette.surfaceElevated)
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        if (badgeCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-9).dp, y = 9.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(BrstiRoyalBlue)
            )
        }
    }
}

@Composable
fun BrstiTopBar(
    title: String,
    isBack: Boolean,
    onLeftClick: () -> Unit,
    onBellClick: () -> Unit,
    unreadNotifCount: Int = 0,
    leftTestTag: String = if (isBack) "top_back_btn" else "top_menu_btn",
    bellTestTag: String = "top_notifications_btn"
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        NeuCircleIconButton(
            icon = if (isBack) Icons.AutoMirrored.Rounded.ArrowBack else Icons.Rounded.Menu,
            contentDescription = if (isBack) "Back" else "Open menu",
            onClick = onLeftClick,
            modifier = Modifier.testTag(leftTestTag)
        )
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 23.sp
            ),
            color = LocalBrstiPalette.current.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        NeuCircleIconButton(
            icon = Icons.Rounded.Notifications,
            contentDescription = "Notifications",
            onClick = onBellClick,
            badgeCount = unreadNotifCount,
            modifier = Modifier.testTag(bellTestTag)
        )
    }
}

@Composable
fun NeuCardContainer(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val base = modifier.neuRaised(
        cornerRadius = cornerRadius,
        elevation = 8.dp,
        backgroundColor = NeuSurfaceElevated
    )
    val finalModifier = if (onClick != null) {
        base
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    } else {
        base
    }
    Column(
        modifier = finalModifier.padding(16.dp),
        content = content
    )
}

@Composable
fun NeuGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(54.dp)
            .clip(RoundedCornerShape(27.dp))
            .background(
                Brush.horizontalGradient(
                    colors = if (enabled) {
                        listOf(BrstiSkyBlue, BrstiRoyalBlue)
                    } else {
                        listOf(TextMuted.copy(alpha = 0.55f), TextMuted.copy(alpha = 0.7f))
                    }
                )
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White
        )
    }
}

@Composable
fun NeuPillInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    singleLine: Boolean = true
) {
    val palette = LocalBrstiPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .neuInset(cornerRadius = 26.dp, backgroundColor = palette.recessedBg)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = palette.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
        }
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                textStyle = TextStyle(
                    color = palette.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                ),
                cursorBrush = SolidColor(BrstiRoyalBlue),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun NeuToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrstiPalette.current
    val thumbOffset by animateDpAsState(if (checked) 24.dp else 2.dp, label = "neu_switch_offset")
    val trackColor by animateColorAsState(
        targetValue = if (checked) BrstiRoyalBlue else palette.recessedBg,
        label = "neu_switch_track"
    )
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(width = 56.dp, height = 48.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onCheckedChange(!checked) }
    ) {
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 28.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(trackColor)
                .border(1.dp, if (palette.isDark) Color.White.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset, y = 2.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
    }
}

@Composable
fun BrstiBottomNavBar(
    activeTab: BrstiBottomTab,
    isMicActive: Boolean,
    onSelectHome: () -> Unit,
    onSelectScan: () -> Unit,
    onToggleMic: () -> Unit,
    onSelectYaadein: () -> Unit,
    onSelectChat: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.BottomCenter,
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .neuRaised(cornerRadius = 30.dp, elevation = 10.dp, backgroundColor = NeuSurfaceElevated)
                .padding(horizontal = 8.dp)
        ) {
            BottomNavTabItem(
                icon = Icons.Rounded.Home,
                label = "Home",
                selected = activeTab == BrstiBottomTab.HOME,
                onClick = onSelectHome,
                modifier = Modifier.testTag("nav_tab_home")
            )
            BottomNavTabItem(
                icon = Icons.Rounded.QrCodeScanner,
                label = "Scan",
                selected = activeTab == BrstiBottomTab.SCAN,
                onClick = onSelectScan,
                modifier = Modifier.testTag("nav_tab_scan")
            )
            Spacer(Modifier.width(72.dp))
            BottomNavTabItem(
                icon = Icons.Rounded.Favorite,
                label = "Yaadein",
                selected = activeTab == BrstiBottomTab.YAADEIN,
                onClick = onSelectYaadein,
                modifier = Modifier.testTag("nav_tab_yaadein")
            )
            BottomNavTabItem(
                icon = Icons.AutoMirrored.Rounded.Chat,
                label = "Chat",
                selected = activeTab == BrstiBottomTab.CHAT,
                onClick = onSelectChat,
                modifier = Modifier.testTag("nav_tab_chat")
            )
        }

        // Elevated center glowing blue Mic / Stop orb
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-14).dp)
                .minimumInteractiveComponentSize()
                .size(64.dp)
                .drawBehind {
                    drawIntoCanvas { canvas ->
                        val paint = Paint().apply {
                            isAntiAlias = true
                            color = BrstiRoyalBlue.toArgb()
                            setShadowLayer(22f, 0f, 10f, BrstiRoyalBlue.copy(alpha = 0.52f).toArgb())
                        }
                        canvas.nativeCanvas.drawCircle(
                            size.width / 2f,
                            size.height / 2f,
                            size.minDimension / 2f,
                            paint
                        )
                    }
                }
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = if (isMicActive) {
                            listOf(Color(0xFFFF5C7C), Color(0xFFE0315A))
                        } else {
                            listOf(BrstiSkyBlue, BrstiRoyalBlue)
                        }
                    )
                )
                .border(2.5.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                .clickable(onClick = onToggleMic)
                .testTag("nav_center_mic_btn")
        ) {
            Icon(
                imageVector = if (isMicActive) Icons.Rounded.Stop else Icons.Rounded.Mic,
                contentDescription = if (isMicActive) "Stop Brsti mic" else "Start Brsti mic",
                tint = Color.White,
                modifier = Modifier.size(30.dp)
            )
        }
    }
}

@Composable
private fun RowScope.BottomNavTabItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val itemBg = if (selected) BrstiRoyalBlue.copy(alpha = 0.14f) else Color.Transparent
    val tint = if (selected) BrstiSkyBlue else LocalBrstiPalette.current.textSecondary
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .height(52.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(itemBg)
            .clickable(onClick = onClick)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.sp
            ),
            color = tint,
            maxLines = 1
        )
    }
}

@Composable
fun BrstiDrawerContent(
    selectedDestination: BrstiDrawerDestination,
    onSelect: (BrstiDrawerDestination) -> Unit,
    isAdmin: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalBrstiPalette.current
    var searchQuery by remember { mutableStateOf("") }
    val q = searchQuery.trim().lowercase()

    val iconFor: (BrstiDrawerDestination) -> ImageVector = { d ->
        when (d) {
            BrstiDrawerDestination.HOME, BrstiDrawerDestination.BRSTI_HOME -> Icons.Rounded.Home
            BrstiDrawerDestination.KIDS_STUDY -> Icons.Rounded.MenuBook
            BrstiDrawerDestination.AI_TOOLS -> Icons.Rounded.AutoAwesome
            BrstiDrawerDestination.BROWSER -> Icons.Rounded.Language
            BrstiDrawerDestination.MARKETS -> Icons.Rounded.ShowChart
            BrstiDrawerDestination.MARKETING -> Icons.Rounded.Storefront
            BrstiDrawerDestination.DOCUMENTS -> Icons.Rounded.Description
            BrstiDrawerDestination.PHOTOS -> Icons.Rounded.PhotoLibrary
            BrstiDrawerDestination.CODING -> Icons.Rounded.Code
            BrstiDrawerDestination.TERMINAL -> Icons.Rounded.Terminal
            BrstiDrawerDestination.ACCESSIBILITY -> Icons.Rounded.AccessibilityNew
            BrstiDrawerDestination.SETTINGS -> Icons.Rounded.Settings
            BrstiDrawerDestination.RULES -> Icons.Rounded.Rule
            BrstiDrawerDestination.PC_PHONE -> Icons.Rounded.Link
            BrstiDrawerDestination.PRIVACY -> Icons.Rounded.PrivacyTip
            BrstiDrawerDestination.ABOUT -> Icons.Rounded.Info
            BrstiDrawerDestination.UPGRADE -> Icons.Rounded.Favorite
            BrstiDrawerDestination.NOTIFICATIONS -> Icons.Rounded.Notifications
            BrstiDrawerDestination.ADMIN_APP_BUILDER -> Icons.Rounded.Code
        }
    }

    val grouped = remember(q, isAdmin) {
        BrstiDrawerDestination.entries
            .filter { isAdmin || it.group != "ADMIN" }
            .filter { q.isEmpty() || it.label.lowercase().contains(q) || it.group.lowercase().contains(q) }
            .groupBy { it.group }
    }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(304.dp)
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.bgTop, palette.bgMid, palette.bgBottom)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        // Brand Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 16.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_naira_same_face_icon),
                contentDescription = "Brsti Ai icon",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.5.dp, if (palette.isDark) palette.outline else Color.White, RoundedCornerShape(14.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "Brsti Ai",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = palette.textPrimary
                )
                Text(
                    text = "Your Personal AI Assistant",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }

        // Recessed search box
        NeuPillInput(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = "Settings me dhundo",
            leadingIcon = Icons.Rounded.Search,
            modifier = Modifier
                .padding(bottom = 14.dp)
                .testTag("drawer_search_input")
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            grouped.forEach { (group, items) ->
                Text(
                    text = group,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp
                    ),
                    color = palette.textSecondary,
                    modifier = Modifier.padding(top = 6.dp, start = 6.dp, bottom = 2.dp)
                )
                items.forEach { item ->
                    val isSelected = item == selectedDestination
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .height(50.dp)
                            .then(
                                if (isSelected) {
                                    Modifier
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(Brush.horizontalGradient(listOf(BrstiSkyBlue, BrstiRoyalBlue)))
                                } else {
                                    Modifier.neuRaised(cornerRadius = 22.dp, elevation = 5.dp, backgroundColor = palette.surfaceElevated)
                                }
                            )
                            .clickable { onSelect(item) }
                            .padding(horizontal = 16.dp)
                            .testTag("drawer_item_${item.name.lowercase()}")
                    ) {
                        Icon(
                            imageVector = iconFor(item),
                            contentDescription = item.label,
                            tint = if (isSelected) Color.White else BrstiSkyBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isSelected) Color.White else palette.textPrimary
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        Text(
            text = "Brsti Ai v2.0 • Personal Edition",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textMuted,
            modifier = Modifier.padding(top = 8.dp, start = 6.dp)
        )
    }
}
