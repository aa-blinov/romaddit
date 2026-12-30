package dev.romaddit.mod

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedFilterRulesTest {
    private class NormalPost
    private class FakeFeedSurvey
    private class FakeRecommendationContextCell
    private class FakeAdPost
    private class FakeContainer(val cells: List<Any?>)

    @Test
    fun classifiesKnownMarkers() {
        assertTrue(FeedFilterRules.isAdElementClassName("qq0"))
        assertTrue(FeedFilterRules.isAdElementClassName("y01"))
        assertTrue(FeedFilterRules.isAdElementClassName("com.reddit.ads.model.AdItem"))
        assertTrue(FeedFilterRules.isAdElementClassName("com.example.PromotedCommunityPost"))
        assertFalse(FeedFilterRules.isAdElementClassName("com.reddit.feeds.NormalPost"))

        assertTrue(FeedFilterRules.isRecommendationCellClassName("rad0"))
        assertTrue(FeedFilterRules.isRecommendationCellClassName("com.reddit.RichTextRecommendationContextCell"))
        assertFalse(FeedFilterRules.isRecommendationCellClassName("com.reddit.feeds.NormalCell"))

        assertTrue(FeedFilterRules.isClutterElementClassName("myj"))
        assertTrue(FeedFilterRules.isClutterElementClassName("com.reddit.contributioncopilot.Card"))
        assertTrue(FeedFilterRules.isClutterElementClassName("com.reddit.communityguidance.Banner"))
        assertTrue(FeedFilterRules.isClutterElementClassName("com.reddit.contributorinspiration.Prompt"))
        assertFalse(FeedFilterRules.isClutterElementClassName("com.reddit.feeds.NormalPost"))
    }

    @Test
    fun filtersAdsRecommendedAndClutterAndPreservesNormalPosts() {
        val normal1 = NormalPost()
        val normal2 = FakeContainer(listOf(NormalPost()))
        val adPost = FakeAdPost()
        val recPost = FakeContainer(listOf(FakeRecommendationContextCell()))
        val clutterPost = FakeContainer(listOf(FakeFeedSurvey()))

        val input = listOf(normal1, adPost, recPost, clutterPost, normal2)
        val result = FeedFilterRules.filterElements(
            elements = input,
            removeAds = true,
            hideRecommended = true,
            hideClutter = true,
            cellsExtractor = { (it as? FakeContainer)?.cells }
        )

        assertEquals(listOf(normal1, normal2), result.elements)
        assertEquals(1, result.adsRemoved)
        assertEquals(1, result.recommendedRemoved)
        assertEquals(1, result.clutterRemoved)
    }

    @Test
    fun keepsAllItemsWhenTogglesAreDisabled() {
        val input = listOf(FakeAdPost(), FakeFeedSurvey(), FakeContainer(listOf(FakeRecommendationContextCell())))
        val result = FeedFilterRules.filterElements(
            elements = input,
            removeAds = false,
            hideRecommended = false,
            hideClutter = false,
            cellsExtractor = { (it as? FakeContainer)?.cells }
        )

        assertEquals(input, result.elements)
        assertEquals(0, result.totalRemoved)
    }
}
