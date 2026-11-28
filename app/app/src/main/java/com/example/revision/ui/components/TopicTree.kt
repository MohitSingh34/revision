package com.example.revision.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.revision.data.model.Card

data class TopicNode(
    val name: String,
    val path: List<String>,
    val cards: MutableList<Card> = mutableListOf(),
    val children: MutableMap<String, TopicNode> = mutableMapOf()
)

fun buildTopicTree(cards: List<Card>): List<TopicNode> {
    val root = TopicNode("Root", emptyList())
    for (card in cards) {
        val path = card.effectiveTopicPath()
        var current = root
        val currentPath = mutableListOf<String>()
        for (segment in path) {
            currentPath.add(segment)
            current = current.children.getOrPut(segment) {
                TopicNode(segment, currentPath.toList())
            }
        }
        current.cards.add(card)
    }
    return root.children.values.toList().sortedBy { it.name }
}

fun countCardsInBranch(node: TopicNode): Int {
    var count = node.cards.size
    for (child in node.children.values) {
        count += countCardsInBranch(child)
    }
    return count
}

@Composable
fun TopicTree(
    cards: List<Card>,
    selectedTopicPath: List<String>,
    onOpenTopicCards: (TopicNode) -> Unit,
    onDeleteBranch: (List<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    val tree = remember(cards) { buildTopicTree(cards) }

    LazyColumn(modifier = modifier.fillMaxSize()) {
        items(tree, key = { it.path.joinToString("/") }) { node ->
            TopicTreeNodeView(
                node = node,
                depth = 0,
                selectedTopicPath = selectedTopicPath,
                onOpenTopicCards = onOpenTopicCards,
                onDeleteBranch = onDeleteBranch
            )
        }
    }
}

@Composable
private fun TopicTreeNodeView(
    node: TopicNode,
    depth: Int,
    selectedTopicPath: List<String>,
    onOpenTopicCards: (TopicNode) -> Unit,
    onDeleteBranch: (List<String>) -> Unit
) {
    val isInSelectedBranch = selectedTopicPath.size >= node.path.size &&
        selectedTopicPath.take(node.path.size) == node.path
    val isExactSelected = selectedTopicPath == node.path
    var expanded by remember(node.path) { mutableStateOf(isInSelectedBranch) }
    val hasChildren = node.children.isNotEmpty()
    val totalCardsInBranch = remember(node) { countCardsInBranch(node) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 2.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (isExactSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                )
                .clickable {
                    if (hasChildren) {
                        // Tapping a parent topic expands/collapses its hierarchy instead of opening all notes
                        expanded = !expanded
                    } else {
                        // Tapping a leaf topic opens its notes/cards
                        onOpenTopicCards(node)
                    }
                }
                .padding(start = (8 + depth * 14).dp, top = 7.dp, bottom = 7.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasChildren) {
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Expand/Collapse",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Default.FolderOpen else Icons.Default.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp)
                )
            } else {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    modifier = Modifier.size(16.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = node.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isExactSelected || hasChildren) FontWeight.Medium else FontWeight.Normal,
                color = if (isExactSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            // Count badge (tapping badge on a parent also lets you open all cards in that branch if desired)
            Surface(
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .clickable { onOpenTopicCards(node) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = "$totalCardsInBranch",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            IconButton(
                onClick = { onDeleteBranch(node.path) },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete topic branch",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = expanded && hasChildren,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column {
                node.children.values.sortedBy { it.name }.forEach { child ->
                    TopicTreeNodeView(
                        node = child,
                        depth = depth + 1,
                        selectedTopicPath = selectedTopicPath,
                        onOpenTopicCards = onOpenTopicCards,
                        onDeleteBranch = onDeleteBranch
                    )
                }
            }
        }
    }
}
