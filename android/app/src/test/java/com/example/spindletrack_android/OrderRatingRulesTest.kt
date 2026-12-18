package com.example.spindletrack_android

import com.example.spindletrack_android.data.api.ApiErrorResponse
import com.example.spindletrack_android.data.api.OrderRatingDto
import com.example.spindletrack_android.data.api.OrderRatingRequest
import com.example.spindletrack_android.data.api.SessionJson
import com.example.spindletrack_android.data.api.WebsiteApiErrorMapper
import com.example.spindletrack_android.data.orders.OrderRatingRules
import com.example.spindletrack_android.data.orders.RatingEditState
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class OrderRatingRulesTest {

    private fun httpError(status: Int, body: String? = null): HttpException {
        val responseBody = (body ?: "").toResponseBody("application/json".toMediaType())
        return HttpException(Response.error<Any>(status, responseBody))
    }

    private fun errorBody(message: String?, code: String? = null): String {
        val payload = ApiErrorResponse(message = message, code = code)
        return SessionJson.json.encodeToString(ApiErrorResponse.serializer(), payload)
    }

    @Test
    fun `eligibility requires claimed stage like website and backend`() {
        assertTrue(OrderRatingRules.isEligible("CLAIMED"))
        assertTrue(OrderRatingRules.isEligible(" claimed "))
        assertFalse(OrderRatingRules.isEligible("READY"))
        assertFalse(OrderRatingRules.isEligible("RECEIVED"))
        assertFalse(OrderRatingRules.isEligible("WASHING"))
        assertFalse(OrderRatingRules.isEligible("CANCELLED"))
        assertFalse(OrderRatingRules.isEligible(null))
        assertFalse(OrderRatingRules.isEligible(""))
    }

    @Test
    fun `normalizes rating dto and returns null for missing stars`() {
        val rated = OrderRatingDto(stars = 4, comment = "Great", createdAt = "t1", updatedAt = "t2")
        assertEquals(rated, OrderRatingRules.normalizeRating(rated))
        assertNull(OrderRatingRules.normalizeRating(OrderRatingDto(stars = 0)))
        assertNull(OrderRatingRules.normalizeRating(OrderRatingDto()))
        assertNull(OrderRatingRules.normalizeRating(null))
    }

    @Test
    fun `rating words match website labels`() {
        assertEquals("Poor", OrderRatingRules.ratingWord(1))
        assertEquals("Fair", OrderRatingRules.ratingWord(2))
        assertEquals("Good", OrderRatingRules.ratingWord(3))
        assertEquals("Very good", OrderRatingRules.ratingWord(4))
        assertEquals("Excellent", OrderRatingRules.ratingWord(5))
        assertEquals(
            listOf("Select stars", "Poor", "Fair", "Good", "Very good", "Excellent"),
            OrderRatingRules.RATING_WORDS
        )
    }

    @Test
    fun `validates stars and builds trimmed payload`() {
        assertEquals("Choose a star rating first.", OrderRatingRules.validateStars(0))
        assertEquals("Choose a star rating first.", OrderRatingRules.validateStars(6))
        assertNull(OrderRatingRules.validateStars(1))
        assertNull(OrderRatingRules.validateStars(5))

        val trimmed = OrderRatingRules.buildRequest(4, "  Great and fast  ")
        assertEquals(4, trimmed.stars)
        assertEquals("Great and fast", trimmed.comment)

        val blank = OrderRatingRules.buildRequest(3, "   ")
        assertEquals(3, blank.stars)
        assertNull(blank.comment)
    }

    @Test
    fun `comment input clamps to 300 characters and request decodes roundtrip`() {
        val tooLong = "a".repeat(301)
        val clamped = OrderRatingRules.clampComment(tooLong)
        assertEquals(300, clamped.length)

        val request = OrderRatingRules.buildRequest(5, OrderRatingRules.clampComment(" a".repeat(200)))
        assertTrue(request.comment!!.length <= 300)
        val encoded = SessionJson.json.encodeToString(OrderRatingRequest.serializer(), request)
        assertTrue(encoded.contains("\"stars\":5"))
        val decoded = SessionJson.json.decodeFromString(OrderRatingRequest.serializer(), encoded)
        assertEquals(request, decoded)

        val noComment = OrderRatingRules.buildRequest(2, "  ")
        val noCommentEncoded = SessionJson.json.encodeToString(OrderRatingRequest.serializer(), noComment)
        assertFalse(noCommentEncoded.contains("comment"))
        val noCommentDecoded = SessionJson.json.decodeFromString(
            OrderRatingRequest.serializer(),
            noCommentEncoded
        )
        assertEquals(2, noCommentDecoded.stars)
        assertNull(noCommentDecoded.comment)
    }

    @Test
    fun `rating edit state transitions clear errors and cancel back to saved view`() {
        val saved = OrderRatingDto(stars = 4, comment = "Nice")
        val begun = OrderRatingRules.beginEdit(saved)
        assertEquals(RatingEditState(stars = 4, hover = 0, comment = "Nice", error = null, editing = true), begun)

        val newRating = OrderRatingRules.beginEdit(null)
        assertEquals(RatingEditState(stars = 0, hover = 0, comment = "", error = null, editing = true), newRating)

        val withError = newRating.copy(error = OrderRatingRules.MISSING_STARS_MESSAGE)
        val selected = OrderRatingRules.selectStars(withError, 5)
        assertEquals(5, selected.stars)
        assertEquals(0, selected.hover)
        assertNull(selected.error)

        val clampedSelection = OrderRatingRules.selectStars(withError, 99)
        assertEquals(5, clampedSelection.stars)

        val hovered = OrderRatingRules.hoverStars(selected, 3)
        assertEquals(3, hovered.hover)
        val hoveredReset = OrderRatingRules.hoverStars(selected, -2)
        assertEquals(0, hoveredReset.hover)

        val updated = OrderRatingRules.updateComment(withError, "  hello")
        assertEquals("  hello", updated.comment)
        assertNull(updated.error)
        val clamped = OrderRatingRules.updateComment(withError, "x".repeat(305))
        assertEquals(300, clamped.comment.length)

        assertEquals(OrderRatingRules.MISSING_STARS_MESSAGE, OrderRatingRules.submitError(newRating))
        assertNull(OrderRatingRules.submitError(selected))

        val cancelled = OrderRatingRules.cancelEdit()
        assertEquals(RatingEditState(), cancelled)
        assertFalse(cancelled.editing)
    }

    @Test
    fun `list prompt shows only for claimed unrated orders and failed loads stay hidden`() {
        assertTrue(OrderRatingRules.promptVisible("CLAIMED", false))
        assertFalse(OrderRatingRules.promptVisible("CLAIMED", true))
        assertFalse(OrderRatingRules.promptVisible("CLAIMED", null))
        assertFalse(OrderRatingRules.promptVisible("READY", false))
        assertFalse(OrderRatingRules.promptVisible(null, false))
        assertEquals(24, OrderRatingRules.LIST_PROMPT_LIMIT)
    }

    @Test
    fun `rating errors map backend messages and website fallbacks`() {
        assertEquals(
            "Choose between 1 and 5 stars.",
            OrderRatingRules.errorMessage(httpError(400, errorBody("Choose between 1 and 5 stars.")))
        )
        assertEquals(
            "Keep your comment under 300 characters.",
            OrderRatingRules.errorMessage(httpError(400, errorBody("Keep your comment under 300 characters.")))
        )
        assertEquals(
            "Ratings open once the order is claimed.",
            OrderRatingRules.errorMessage(httpError(409, errorBody("Ratings open once the order is claimed.")))
        )
        assertEquals(
            "Order was not found.",
            OrderRatingRules.errorMessage(httpError(404, errorBody("Order was not found.")))
        )
        assertEquals(
            WebsiteApiErrorMapper.SIGN_IN_REQUIRED,
            OrderRatingRules.errorMessage(httpError(401, errorBody("Unauthorized")))
        )
        assertEquals(
            "The shop status changed before this action completed. Refresh and try again.",
            OrderRatingRules.errorMessage(httpError(409, errorBody(null)))
        )
        assertEquals(
            OrderRatingRules.SAVE_FALLBACK,
            OrderRatingRules.errorMessage(httpError(500))
        )
        assertEquals("Thanks for rating this shop!", OrderRatingRules.SUCCESS_MESSAGE)
    }
}
