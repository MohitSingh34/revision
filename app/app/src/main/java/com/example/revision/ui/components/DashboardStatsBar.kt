package com.example.revision.ui.components

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.revision.data.model.Card
import com.example.revision.domain.spacedrepetition.SpacedRepetitionEngine
import com.example.revision.ui.theme.GitHubDanger
import com.example.revision.ui.theme.GitHubPrimary
import com.example.revision.ui.theme.GitHubPurple
import com.example.revision.ui.theme.GitHubSuccess
import com.example.revision.ui.theme.GitHubWarning
import com.example.revision.ui.viewmodels.GameSessionStats

@Composable
fun DashboardStatsBar(
    cards: List<Card>,
    gameStats: GameSessionStats,
    modifier: Modifier = Modifier
) {
    val total = cards.size
    val dueNow = cards.count { SpacedRepetitionEngine.isDue(it) }
    val draft = cards.count { it.reviewStatus == "draft" }
    val verified = cards.count { it.reviewStatus == "verified" }
    val mastered = cards.count { it.retention.status == "mastered" }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatItem("Total", total, GitHubPrimary)
            StatItem("Due", dueNow, GitHubDanger)
            StatItem("Draft", draft, GitHubWarning)
            StatItem("Verified", verified, GitHubPurple)
            StatItem("Mastered", mastered, GitHubSuccess)
            Spacer(modifier = Modifier.width(4.dp))
            StatItem("⚡ XP", gameStats.xp, Color(0xFFF0883E))
            StatItem("🔥 Streak", gameStats.streak, Color(0xFFFF7B72))
        }
    }
}

@Composable
private fun StatItem(label: String, count: Int, color: Color) {
    val animatedCount by animateIntAsState(
        targetValue = count,
        animationSpec = spring(),
        label = "stat_$label"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = animatedCount.toString(),
            color = color,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
