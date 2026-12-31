package com.ovolife.app.ui.screen.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.captionBar
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.FixedScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ovolife.app.R
import com.ovolife.app.ui.component.material.ExpressiveScaffold
import com.ovolife.app.ui.component.material.SegmentedColumn
import com.ovolife.app.ui.component.material.SegmentedListItem
import com.ovolife.app.ui.component.material.TopBarBackButton
import com.ovolife.app.ui.component.material.expressiveTopAppBarColors
import com.ovolife.app.ui.component.material.LocalListItemShapes
import androidx.compose.foundation.background

@Composable
fun AboutScreenMaterial(
    state: AboutUiState,
    actions: AboutScreenActions,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    ExpressiveScaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(state.title) },
                navigationIcon = {
                    TopBarBackButton(onClick = actions.onBack)
                },
                colors = expressiveTopAppBarColors(),
                scrollBehavior = scrollBehavior
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .nestedScroll(scrollBehavior.nestedScrollConnection)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(80.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ovolife_logo),
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                        )
                    }
                    Text(
                        modifier = Modifier.padding(top = 12.dp),
                        text = state.appName,
                        fontWeight = FontWeight.Medium,
                        fontSize = MaterialTheme.typography.headlineMedium.fontSize
                    )
                    Text(
                        text = state.versionName,
                        fontSize = MaterialTheme.typography.bodyMedium.fontSize
                    )
                }
            }
            item {
                SegmentedColumn(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    content = listOf<@Composable () -> Unit>({
                        val accent = MaterialTheme.colorScheme.primary
                        SegmentedListItem(
                            onClick = actions.onStar,
                            modifier = Modifier
                                .clip(requireNotNull(LocalListItemShapes.current).shape)
                                .background(MaterialTheme.colorScheme.surfaceBright)
                                .starBackground(accent),
                            colors = ListItemDefaults.segmentedColors(containerColor = Color.Transparent),
                            leadingContent = { Icon(Icons.Filled.Star, null, tint = accent) },
                            headlineContent = { Text(state.starLabel, color = accent, fontWeight = FontWeight.SemiBold) },
                            trailingContent = state.starCount?.let { count ->
                                { Text(count.toString(), color = accent, fontWeight = FontWeight.SemiBold) }
                            },
                        )
                    }) + state.links.map<AboutEntry, @Composable () -> Unit> { linkInfo ->
                        {
                            SegmentedListItem(
                                onClick = linkInfo.open,
                                // Match upstream About without restyling other template screens.
                                colors = ListItemDefaults.segmentedColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceBright,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceBright,
                                    supportingContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                headlineContent = { Text(linkInfo.fullText) }
                            )
                        }
                    }
                )
                Spacer(
                    Modifier.height(
                        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() +
                                WindowInsets.captionBar.asPaddingValues().calculateBottomPadding()
                    )
                )
            }
        }
    }
}

