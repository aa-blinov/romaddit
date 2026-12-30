package dev.romaddit.mod

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedFilterRulesTest {
    private class NormalPost
    private class FakeFeedSurvey
    private class FakeRecommendationContextCell
    private class FakeMetadataCell(val isRecommended: Boolean)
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
        assertTrue(FeedFilterRules.isRecommendationCellClassName("com.reddit.onboarding.CommunityRecommendationElement"))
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

    @Test
    fun filtersRecommendedMetadataCellsViaChecker() {
        val subscribedPost = FakeContainer(listOf(FakeMetadataCell(isRecommended = false)))
        val recommendedPost = FakeContainer(listOf(FakeMetadataCell(isRecommended = true)))
        val input = listOf(subscribedPost, recommendedPost)

        val filtered = FeedFilterRules.filterElements(
            elements = input,
            removeAds = true,
            hideRecommended = true,
            hideClutter = true,
            cellsExtractor = { (it as? FakeContainer)?.cells },
            recommendedCellChecker = { cell -> (cell as? FakeMetadataCell)?.isRecommended == true }
        )
        assertEquals(listOf(subscribedPost), filtered.elements)
        assertEquals(1, filtered.recommendedRemoved)

        val kept = FeedFilterRules.filterElements(
            elements = input,
            removeAds = true,
            hideRecommended = false,
            hideClutter = true,
            cellsExtractor = { (it as? FakeContainer)?.cells },
            recommendedCellChecker = { cell -> (cell as? FakeMetadataCell)?.isRecommended == true }
        )
        assertEquals(input, kept.elements)
        assertEquals(0, kept.recommendedRemoved)
    }

    @Test
    fun keepsOneRecommendedPostWhenPageWouldOtherwiseBeEmpty() {
        val adPost = FakeAdPost()
        val rec1 = FakeContainer(listOf(FakeMetadataCell(isRecommended = true)))
        val rec2 = FakeContainer(listOf(FakeMetadataCell(isRecommended = true)))
        val input = listOf(adPost, rec1, rec2)

        val filtered = FeedFilterRules.filterElements(
            elements = input,
            removeAds = true,
            hideRecommended = true,
            hideClutter = true,
            cellsExtractor = { (it as? FakeContainer)?.cells },
            recommendedCellChecker = { cell -> (cell as? FakeMetadataCell)?.isRecommended == true }
        )

        assertEquals(listOf(rec1), filtered.elements)
        assertEquals(1, filtered.adsRemoved)
        assertEquals(1, filtered.recommendedRemoved)
    }

    @Test
    fun invokesOnKeptItemCellsOnceWithExtractedCellsAndForRestoredItem() {
        val normalCells = listOf(NormalPost())
        val normal = FakeContainer(normalCells)
        val rec1Cells = listOf(FakeMetadataCell(isRecommended = true))
        val rec1 = FakeContainer(rec1Cells)
        val rec2 = FakeContainer(listOf(FakeMetadataCell(isRecommended = true)))

        var extractCount = 0
        val seenNormal = ArrayList<Pair<Any, Iterable<Any?>?>>()
        val r1 = FeedFilterRules.filterElements(
            elements = listOf(normal, rec1),
            removeAds = true,
            hideRecommended = true,
            hideClutter = true,
            cellsExtractor = {
                extractCount++
                (it as? FakeContainer)?.cells
            },
            recommendedCellChecker = { cell -> (cell as? FakeMetadataCell)?.isRecommended == true },
            keptItemListener = object : FeedFilterRules.KeptItemListener {
                override fun onKept(item: Any, cells: Iterable<Any?>?) {
                    seenNormal.add(item to cells)
                }
            }
        )
        assertEquals(listOf(normal), r1.elements)
        assertEquals(2, extractCount)
        assertEquals(1, seenNormal.size)
        assertTrue(seenNormal[0].first === normal)
        assertTrue(seenNormal[0].second === normalCells)

        val seenRestored = ArrayList<Pair<Any, Iterable<Any?>?>>()
        val r2 = FeedFilterRules.filterElements(
            elements = listOf(FakeAdPost(), rec1, rec2),
            removeAds = true,
            hideRecommended = true,
            hideClutter = true,
            cellsExtractor = { (it as? FakeContainer)?.cells },
            recommendedCellChecker = { cell -> (cell as? FakeMetadataCell)?.isRecommended == true },
            keptItemListener = object : FeedFilterRules.KeptItemListener {
                override fun onKept(item: Any, cells: Iterable<Any?>?) {
                    seenRestored.add(item to cells)
                }
            }
        )
        assertEquals(listOf(rec1), r2.elements)
        assertEquals(1, seenRestored.size)
        assertTrue(seenRestored[0].first === rec1)
        assertTrue(seenRestored[0].second === rec1Cells)
    }
}
