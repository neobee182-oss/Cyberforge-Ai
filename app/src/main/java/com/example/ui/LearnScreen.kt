package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.LearningCatalog
import com.example.data.LearningModule
import com.example.ui.theme.CyberCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.CyberEmerald
import com.example.ui.theme.CyberNavyElevated
import com.example.ui.theme.CyberNavySurface
import com.example.ui.theme.CyberObsidian
import com.example.ui.theme.CyberOutline
import com.example.ui.theme.CyberTextMuted
import com.example.ui.theme.CyberTextSecondary

@Composable
fun LearnScreen(
    onAskAiTutor: (String) -> Unit
) {
    val modules = remember { LearningCatalog.modules }
    var expandedId by remember { mutableStateOf<String?>(modules.firstOrNull()?.id) }
    val selectedQuizOption = remember { mutableStateMapOf<String, Int>() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.School, contentDescription = null, tint = CyberCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Cybersecurity Learning Center",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Interactive AppSec playbooks, production config snippets, and knowledge checks.",
                style = MaterialTheme.typography.bodyMedium,
                color = CyberTextSecondary
            )
        }

        items(modules, key = { it.id }) { module ->
            val isExpanded = expandedId == module.id
            val chosenIdx = selectedQuizOption[module.id]
            LearningModuleCard(
                module = module,
                expanded = isExpanded,
                selectedOption = chosenIdx,
                onToggleExpand = {
                    expandedId = if (isExpanded) null else module.id
                },
                onSelectOption = { idx ->
                    selectedQuizOption[module.id] = idx
                },
                onAskAiTutor = {
                    onAskAiTutor("Teach me more about '${module.title}' with practical hardening steps and common pitfalls.")
                }
            )
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun LearningModuleCard(
    module: LearningModule,
    expanded: Boolean,
    selectedOption: Int?,
    onToggleExpand: () -> Unit,
    onSelectOption: (Int) -> Unit,
    onAskAiTutor: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CyberNavyElevated),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (expanded) CyberCyan.copy(alpha = 0.5f) else CyberOutline, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            color = CyberCyan.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = module.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = CyberCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Surface(
                            color = CyberNavySurface,
                            shape = RoundedCornerShape(50)
                        ) {
                            Text(
                                text = "${module.difficulty} • ${module.readTimeMinutes}m",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyberTextMuted,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = module.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse module" else "Expand module",
                    tint = CyberCyan
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = module.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = CyberTextSecondary
            )

            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Text(
                        text = "Key Security Takeaways",
                        style = MaterialTheme.typography.titleMedium,
                        color = CyberEmerald
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    module.keyTakeaways.forEach { item ->
                        Row(
                            modifier = Modifier.padding(vertical = 3.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = CyberEmerald,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = item,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Reference Configuration",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyberCyan
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        color = CyberObsidian,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, CyberOutline, RoundedCornerShape(12.dp))
                    ) {
                        Text(
                            text = module.remediationSnippet,
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberEmerald,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Quick Knowledge Check",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = module.quizQuestion,
                        style = MaterialTheme.typography.bodyMedium,
                        color = CyberTextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    module.quizOptions.forEachIndexed { idx, opt ->
                        val isChosen = selectedOption == idx
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectOption(idx) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isChosen,
                                onClick = { onSelectOption(idx) },
                                colors = RadioButtonDefaults.colors(selectedColor = CyberCyan)
                            )
                            Text(
                                text = opt,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White
                            )
                        }
                    }

                    if (selectedOption != null) {
                        val isCorrect = selectedOption == module.correctOptionIndex
                        Surface(
                            color = if (isCorrect) Color(0xFF0A3320) else Color(0xFF3A1320),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                        ) {
                            Text(
                                text = (if (isCorrect) "Correct! " else "Not quite. ") + module.quizExplanation,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isCorrect) CyberEmerald else CyberCrimson,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onAskAiTutor,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyberCyan,
                            contentColor = CyberObsidian
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ask Gemini AI Tutor", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
