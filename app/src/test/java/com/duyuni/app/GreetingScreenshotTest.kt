package com.duyuni.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.duyuni.app.model.OverallDashboardSummary
import com.duyuni.app.ui.screens.FinancialOverviewCard
import com.duyuni.app.ui.theme.DainTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = RobolectricDeviceQualifiers.Pixel8, sdk = [34])
class GreetingScreenshotTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun greeting_screenshot() {
    composeTestRule.setContent {
      DainTheme {
        FinancialOverviewCard(
          summary = OverallDashboardSummary(
            totalOwedToUser = 15000.0,
            totalUserOwes = 5000.0,
            netBalance = 10000.0,
            activeDebtsCount = 2,
            overdueDebtsCount = 0
          ),
          onRecordLentClick = {},
          onRecordBorrowedClick = {}
        )
      }
    }

    composeTestRule.onRoot().captureRoboImage(filePath = "src/test/screenshots/greeting.png")
  }
}
