package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalPdTheme

data class PdNavTab(
  val index: Int,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val tag: String,
)

private val PD_NAV_TABS =
  listOf(
    PdNavTab(0, R.string.nav_chats, Icons.Filled.Sms, Icons.Outlined.Sms, "tab_chats"),
    PdNavTab(1, R.string.nav_contacts, Icons.Filled.Group, Icons.Outlined.Group, "tab_contacts"),
    PdNavTab(2, R.string.nav_phone, Icons.Filled.Call, Icons.Outlined.Call, "tab_phone"),
    PdNavTab(3, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "tab_settings"),
  )

@Composable
fun MainContainerScreen(
  initialTab: Int = 0,
  requestedTab: Int? = null,
  onConsumeRequestedTab: () -> Unit = {},
  chatsContent: @Composable (onSwitchTab: (Int) -> Unit) -> Unit,
  contactsContent: @Composable () -> Unit,
  phoneContent: @Composable () -> Unit,
  settingsContent: @Composable () -> Unit,
) {
  var selectedTab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
  val theme = LocalPdTheme.current

  LaunchedEffect(requestedTab) {
    if (requestedTab != null) {
      selectedTab = requestedTab.coerceIn(0, 3)
      onConsumeRequestedTab()
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize().background(theme.background)) {
    val useRail = maxWidth >= 600.dp

    if (useRail) {
      Row(modifier = Modifier.fillMaxSize()) {
        NavigationRail(
          containerColor = theme.navBarBackground,
          contentColor = theme.navSelected,
        ) {
          PD_NAV_TABS.forEach { tab ->
            val selected = selectedTab == tab.index
            NavigationRailItem(
              selected = selected,
              onClick = { selectedTab = tab.index },
              icon = {
                Icon(
                  imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                  contentDescription = stringResource(tab.labelRes),
                )
              },
              label = {
                Text(
                  text = stringResource(tab.labelRes),
                  fontFamily = FontFamily.SansSerif,
                  fontSize = 11.sp,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  maxLines = 1,
                )
              },
              colors =
                NavigationRailItemDefaults.colors(
                  selectedIconColor = theme.navSelected,
                  selectedTextColor = theme.navSelected,
                  unselectedIconColor = theme.navUnselected,
                  unselectedTextColor = theme.navUnselected,
                  indicatorColor = theme.primary.copy(alpha = 0.14f),
                ),
              modifier = Modifier.testTag(tab.tag),
            )
          }
        }
        androidx.compose.foundation.layout.Box(modifier = Modifier.weight(1f).fillMaxSize()) {
          when (selectedTab) {
            0 -> chatsContent { selectedTab = it }
            1 -> contactsContent()
            2 -> phoneContent()
            else -> settingsContent()
          }
        }
      }
    } else {
      Scaffold(
        containerColor = theme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
          androidx.compose.foundation.layout.Column {
            HorizontalDivider(thickness = 0.8.dp, color = theme.cardBorder.copy(alpha = 0.65f))
            NavigationBar(
              containerColor = theme.navBarBackground,
              tonalElevation = 0.dp,
              windowInsets = WindowInsets.navigationBars,
            ) {
              PD_NAV_TABS.forEach { tab ->
                val selected = selectedTab == tab.index
                NavigationBarItem(
                  selected = selected,
                  onClick = { selectedTab = tab.index },
                  icon = {
                    Icon(
                      imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                      contentDescription = stringResource(tab.labelRes),
                    )
                  },
                  label = {
                    Text(
                      text = stringResource(tab.labelRes),
                      fontFamily = FontFamily.SansSerif,
                      fontSize = 11.sp,
                      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                      maxLines = 1,
                    )
                  },
                  colors =
                    NavigationBarItemDefaults.colors(
                      selectedIconColor = theme.navSelected,
                      selectedTextColor = theme.navSelected,
                      unselectedIconColor = theme.navUnselected,
                      unselectedTextColor = theme.navUnselected,
                      indicatorColor = theme.primary.copy(alpha = if (theme.isDark) 0.22f else 0.14f),
                    ),
                  modifier = Modifier.testTag(tab.tag),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        androidx.compose.foundation.layout.Box(
          modifier = Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding())
        ) {
          when (selectedTab) {
            0 -> chatsContent { selectedTab = it }
            1 -> contactsContent()
            2 -> phoneContent()
            else -> settingsContent()
          }
        }
      }
    }
  }
}
