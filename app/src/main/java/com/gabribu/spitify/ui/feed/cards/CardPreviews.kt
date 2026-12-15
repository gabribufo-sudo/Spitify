package com.gabribu.spitify.ui.feed.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * Visual verification previews for uniform card height, 16:9 wide aspect ratio,
 * small corner radius (4dp), 2-line fixed text container, and non-Latin text rendering
 * across square and wide card variants.
 */

@Composable
private fun PreviewCardArtworkPlaceholder(
    width: androidx.compose.ui.unit.Dp,
    height: androidx.compose.ui.unit.Dp,
    label: String,
) {
    Box(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(CardTokens.coverCornerRadius))
            .background(Color(0xFF282828)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color(0xFFAAAAAA),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Preview(name = "1. Uniform Height Comparison (Square vs Wide)", showBackground = true, backgroundColor = 0xFF121212)
@Composable
fun CardUniformHeightComparisonPreview() {
    val coverHeight = 160.dp
    val squareWidth = coverHeight
    val wideWidth = coverHeight * (16f / 9f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
        verticalAlignment = Alignment.Top,
    ) {
        // Square Card
        Column(modifier = Modifier.width(squareWidth)) {
            PreviewCardArtworkPlaceholder(width = squareWidth, height = coverHeight, label = "Square (1:1)")
            Spacer(modifier = Modifier.height(CardTokens.coverToTextGap))
            CardTextArea(
                title = "Naal Naal Ve",
                infoLine = "Darshan Raval & Suvarna Tiwari â€¢ 4.9M",
            )
        }

        // Wide Card
        Column(modifier = Modifier.width(wideWidth)) {
            PreviewCardArtworkPlaceholder(width = wideWidth, height = coverHeight, label = "Wide (16:9)")
            Spacer(modifier = Modifier.height(CardTokens.coverToTextGap))
            CardTextArea(
                title = "The Everafter",
                infoLine = "EP â€¢ Darshan Raval",
            )
        }
    }
}

@Preview(name = "2. Long Title Ellipsis (1 Line)", showBackground = true, backgroundColor = 0xFF121212)
@Composable
fun CardLongTitleEllipsisPreview() {
    val coverHeight = 160.dp
    val squareWidth = coverHeight
    val wideWidth = coverHeight * (16f / 9f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.width(squareWidth)) {
            PreviewCardArtworkPlaceholder(width = squareWidth, height = coverHeight, label = "Square")
            Spacer(modifier = Modifier.height(CardTokens.coverToTextGap))
            CardTextArea(
                title = "Extremely Long Song Title That Definitely Exceeds One Line And Must Ellipsize Cleanly",
                infoLine = "Very Long Artist Name Feat. Collaborator One & Collaborator Two â€¢ 120M views",
            )
        }

        Column(modifier = Modifier.width(wideWidth)) {
            PreviewCardArtworkPlaceholder(width = wideWidth, height = coverHeight, label = "Wide")
            Spacer(modifier = Modifier.height(CardTokens.coverToTextGap))
            CardTextArea(
                title = "Black Eyed Peas - Pump It [Extreme Bass Boosted Remix 2024 Extended Edition]",
                infoLine = "Manu!Â¡ Bass Music â€¢ 42M views â€¢ 3:45",
            )
        }
    }
}

@Preview(name = "3. Non-Latin Script Rendering (Hindi, Marathi, Tamil)", showBackground = true, backgroundColor = 0xFF121212)
@Composable
fun CardNonLatinScriptPreview() {
    val coverHeight = 160.dp
    val squareWidth = coverHeight

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
        verticalAlignment = Alignment.Top,
    ) {
        // Hindi
        Column(modifier = Modifier.width(squareWidth)) {
            PreviewCardArtworkPlaceholder(width = squareWidth, height = coverHeight, label = "Hindi")
            Spacer(modifier = Modifier.height(CardTokens.coverToTextGap))
            CardTextArea(
                title = "à¤¦à¤¿à¤² à¤¸à¤‚à¤­à¤² à¤œà¤¾ à¤œà¤¼à¤°à¤¾ - à¤«à¤¿à¤° à¤®à¥‹à¤¹à¤¬à¥à¤¬à¤¤ à¤•à¤°à¤¨à¥‡ à¤šà¤²à¤¾ à¤¹à¥ˆ",
                infoLine = "à¤…à¤°à¤¿à¤œà¥€à¤¤ à¤¸à¤¿à¤‚à¤¹, à¤®à¥‹à¤¹à¤®à¥à¤®à¤¦ à¤‡à¤°à¤«à¤¼à¤¾à¤¨ â€¢ à¤®à¤°à¥à¤¡à¤° 2",
            )
        }

        // Marathi
        Column(modifier = Modifier.width(squareWidth)) {
            PreviewCardArtworkPlaceholder(width = squareWidth, height = coverHeight, label = "Marathi")
            Spacer(modifier = Modifier.height(CardTokens.coverToTextGap))
            CardTextArea(
                title = "à¤¦à¥‡à¤µà¤¾ à¤¶à¥à¤°à¥€ à¤—à¤£à¥‡à¤¶à¤¾ - à¤¦à¥‡à¤µà¤¾ à¤¤à¥à¤à¥à¤¯à¤¾ à¤šà¤°à¤£à¥€",
                infoLine = "à¤…à¤œà¤¯-à¤…à¤¤à¥à¤² â€¢ à¤…à¤—à¥à¤¨à¤¿à¤ªà¤¥",
            )
        }

        // Tamil
        Column(modifier = Modifier.width(squareWidth)) {
            PreviewCardArtworkPlaceholder(width = squareWidth, height = coverHeight, label = "Tamil")
            Spacer(modifier = Modifier.height(CardTokens.coverToTextGap))
            CardTextArea(
                title = "à®•à®¾à®¤à®²à¯ à®°à¯‹à®œà®¾à®µà¯‡ à®Žà®™à¯à®•à¯‡ à®Žà®™à¯à®•à¯‡ à®•à®£à¯à®£à¯€à®°à¯ à®µà®´à®¿à®¯à¯à®¤à®Ÿà®¿ à®•à®£à¯à®£à¯‡",
                infoLine = "à®Žà®¸à¯. à®ªà®¿. à®ªà®¾à®²à®šà¯à®ªà¯à®ªà®¿à®°à®®à®£à®¿à®¯à®®à¯ â€¢ à®°à¯‹à®œà®¾",
            )
        }
    }
}

@Preview(name = "4. Missing Info Line Reserved Height", showBackground = true, backgroundColor = 0xFF121212)
@Composable
fun CardMissingInfoLinePreview() {
    val coverHeight = 160.dp
    val squareWidth = coverHeight

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
        verticalAlignment = Alignment.Top,
    ) {
        // Card with title and info line
        Column(modifier = Modifier.width(squareWidth)) {
            PreviewCardArtworkPlaceholder(width = squareWidth, height = coverHeight, label = "Full Info")
            Spacer(modifier = Modifier.height(CardTokens.coverToTextGap))
            CardTextArea(
                title = "Short Title",
                infoLine = "Artist â€¢ Album",
            )
        }

        // Card with null info line: fixed text container preserves exact height
        Column(modifier = Modifier.width(squareWidth)) {
            PreviewCardArtworkPlaceholder(width = squareWidth, height = coverHeight, label = "Missing Info")
            Spacer(modifier = Modifier.height(CardTokens.coverToTextGap))
            CardTextArea(
                title = "Short Title Only",
                infoLine = null,
            )
        }

        // Card with empty string info line: fixed text container preserves exact height
        Column(modifier = Modifier.width(squareWidth)) {
            PreviewCardArtworkPlaceholder(width = squareWidth, height = coverHeight, label = "Empty Info")
            Spacer(modifier = Modifier.height(CardTokens.coverToTextGap))
            CardTextArea(
                title = "Short Title Only",
                infoLine = "",
            )
        }
    }
}

@Preview(name = "5. Mixed Shelf Row Preview", showBackground = true, backgroundColor = 0xFF121212)
@Composable
fun CardMixedShelfRowPreview() {
    val coverHeight = 150.dp
    val squareWidth = coverHeight
    val wideWidth = coverHeight * (16f / 9f)

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF1E1E1E),
        modifier = Modifier.padding(16.dp),
    ) {
        Column(modifier = Modifier.padding(vertical = 16.dp)) {
            Text(
                text = "Darshan's Love Notes",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(modifier = Modifier.height(12.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
            ) {
                item {
                    Column(modifier = Modifier.width(squareWidth)) {
                        PreviewCardArtworkPlaceholder(width = squareWidth, height = coverHeight, label = "Square 1")
                        Spacer(modifier = Modifier.height(CardTokens.coverToTextGap))
                        CardTextArea(title = "Desi Pop Party", infoLine = "Guru Randhawa, Diljit...")
                    }
                }
                item {
                    Column(modifier = Modifier.width(wideWidth)) {
                        PreviewCardArtworkPlaceholder(width = wideWidth, height = coverHeight, label = "Wide 1")
                        Spacer(modifier = Modifier.height(CardTokens.coverToTextGap))
                        CardTextArea(title = "Naal Naal Ve", infoLine = "Darshan Raval & Suvarna Tiwari â€¢ 4.9M")
                    }
                }
                item {
                    Column(modifier = Modifier.width(squareWidth)) {
                        PreviewCardArtworkPlaceholder(width = squareWidth, height = coverHeight, label = "Square 2")
                        Spacer(modifier = Modifier.height(CardTokens.coverToTextGap))
                        CardTextArea(title = "The Everafter", infoLine = "EP â€¢ Darshan Raval")
                    }
                }
            }
        }
    }
}

@Preview(name = "6. Podcast Hero Preview", showBackground = true, backgroundColor = 0xFF0D0D0D)
@Composable
fun PodcastHeroPreview() {
    Box(modifier = Modifier.fillMaxWidth().height(320.dp)) {
        PodcastHeroBackground(
            backgroundUrl = null,
            scrollOffsetY = { 0f },
        )
    }
}

@Preview(name = "7. Episode Card - Long Title", showBackground = true, backgroundColor = 0xFF121212)
@Composable
fun EpisodeCardLongTitlePreview() {
    ShelfPodcastEpisodeCard(
        title = "The Extreme Engineering and Architecture Behind Modern Space Exploration and Human Settlement on Other Planets",
        infoLine = "1.1M views â€¢ Jun 12 â€¢ Redefining Work & Worth",
        artworkUrl = null,
        durationText = "1 hr 14 min",
        progressPercentage = null,
        onClick = {},
        cardWidth = 320.dp,
    )
}

@Preview(name = "8. Episode Card - Hindi / Marathi Title", showBackground = true, backgroundColor = 0xFF121212)
@Composable
fun EpisodeCardHindiMarathiTitlePreview() {
    ShelfPodcastEpisodeCard(
        title = "à¤ªà¥‰à¤¡à¤•à¤¾à¤¸à¥à¤Ÿ: à¤†à¤§à¥à¤¨à¤¿à¤• à¤¤à¤‚à¤¤à¥à¤°à¤œà¥à¤žà¤¾à¤¨ à¤†à¤£à¤¿ à¤µà¤¿à¤¶à¥à¤µà¤¾à¤šà¥€ à¤°à¤¹à¤¸à¥à¤¯à¥‡ - à¤¸à¤‚à¤ªà¥‚à¤°à¥à¤£ à¤šà¤°à¥à¤šà¤¾",
        infoLine = "86K views â€¢ 17h ago â€¢ à¤®à¤°à¤¾à¤ à¥€ à¤µà¤¿à¤šà¤¾à¤°à¤®à¤‚à¤š",
        artworkUrl = null,
        durationText = "45:20",
        progressPercentage = null,
        onClick = {},
        cardWidth = 320.dp,
    )
}

@Preview(name = "9. Episode Card - With Progress", showBackground = true, backgroundColor = 0xFF121212)
@Composable
fun EpisodeCardWithProgressPreview() {
    ShelfPodcastEpisodeCard(
        title = "what happens to Corporate Employees After 45? Financial Realities",
        infoLine = "675K views â€¢ 4d ago â€¢ Business Insiders",
        artworkUrl = null,
        durationText = "19:14",
        progressPercentage = 0.65f,
        onClick = {},
        cardWidth = 320.dp,
    )
}

@Preview(name = "10. Episode Card - Without Progress", showBackground = true, backgroundColor = 0xFF121212)
@Composable
fun EpisodeCardWithoutProgressPreview() {
    ShelfPodcastEpisodeCard(
        title = "Prepare for the Worst. And start saving cash right now.",
        infoLine = "861K views â€¢ Oct 14 â€¢ Let's Chat",
        artworkUrl = null,
        durationText = "20:24",
        progressPercentage = null,
        onClick = {},
        cardWidth = 320.dp,
    )
}

@Preview(name = "11. Popular Shows Row Preview", showBackground = true, backgroundColor = 0xFF121212)
@Composable
fun PopularShowsRowPreview() {
    val sampleShows = listOf(
        com.gabribu.spitify.data.podcast.PodcastShow(
            showId = "show_1",
            title = "Financial Audit",
            publisher = "Caleb Hammer",
        ),
        com.gabribu.spitify.data.podcast.PodcastShow(
            showId = "show_2",
            title = "Good Mythical Morning",
            publisher = "Good Mythical Morning",
        ),
        com.gabribu.spitify.data.podcast.PodcastShow(
            showId = "show_3",
            title = "The Diary Of A CEO",
            publisher = "The Diary Of A CEO",
        ),
    )

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF1E1E1E),
        modifier = Modifier.padding(16.dp),
    ) {
        Column(modifier = Modifier.padding(vertical = 12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Popular shows",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = "See all >",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(sampleShows.size) { index ->
                    val show = sampleShows[index]
                    ShelfSquareCard(
                        title = show.title,
                        infoLine = show.publisher.orEmpty(),
                        artworkUrl = null,
                        onClick = {},
                        cardWidth = 140.dp,
                    )
                }
            }
        }
    }
}




