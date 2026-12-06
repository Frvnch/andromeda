package dev.couchplay.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.couchplay.shared.ui.theme.CouchColors

private data class SimklGuideStep(
    val number: String,
    val title: String,
    val detail: String,
)

private val SIMKL_GUIDE_STEPS = listOf(
    SimklGuideStep(
        number = "1",
        title = "Open Simkl Developer Settings",
        detail = "Visit simkl.com/settings/developer in a web browser and sign in to your Simkl account (or create a free account).",
    ),
    SimklGuideStep(
        number = "2",
        title = "Create a Personal App",
        detail = "Select \"New App\", enter Andromeda as the app name, set the Redirect URI to urn:ietf:wg:oauth:2.0:oob, and save.",
    ),
    SimklGuideStep(
        number = "3",
        title = "Copy Your Client ID",
        detail = "Open your newly created app and copy the Client ID — this is your personal Simkl API key.",
    ),
    SimklGuideStep(
        number = "4",
        title = "Link with PIN",
        detail = "Paste your Client ID below, select Sign In with Simkl, and enter the 8-character code shown on screen at simkl.com/pin.",
    ),
)

@Composable
fun SimklSetupGuideCard(
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .groupedSurface(RoundedCornerShape(14.dp), Color(0x990A0C12))
            .padding(if (compact) 14.dp else 18.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
    ) {
        Text(
            text = "HOW TO GET YOUR SIMKL API KEY",
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp),
            color = CouchColors.AccentStarlight,
        )
        SIMKL_GUIDE_STEPS.forEach { step ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color(0x268AB4F8)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = step.number,
                        color = CouchColors.AccentStarlight,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = step.title,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = if (compact) 13.sp else 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = Color.White,
                    )
                    Text(
                        text = step.detail,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = if (compact) 12.sp else 12.5.sp,
                            lineHeight = if (compact) 17.sp else 18.sp,
                        ),
                        color = CouchColors.TextSecondary,
                    )
                }
            }
        }
    }
}
