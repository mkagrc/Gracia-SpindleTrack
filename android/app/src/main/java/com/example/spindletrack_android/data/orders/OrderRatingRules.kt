package com.example.spindletrack_android.data.orders

import com.example.spindletrack_android.data.api.OrderRatingDto
import com.example.spindletrack_android.data.api.OrderRatingRequest
import com.example.spindletrack_android.data.api.WebsiteApiErrorMapper

data class RatingEditState(
    val stars: Int = 0,
    val hover: Int = 0,
    val comment: String = "",
    val error: String? = null,
    val editing: Boolean = false
)

/**
 * Mirrors frontend RatingCard in the customer order detail page and
 * OrderDetailService rating rules.
 */
object OrderRatingRules {
    const val MAX_COMMENT_LENGTH = 300
    const val ELIGIBLE_STAGE = "CLAIMED"
    const val MISSING_STARS_MESSAGE = "Choose a star rating first."
    const val SAVE_FALLBACK = "Your rating could not be saved."
    const val SUCCESS_MESSAGE = "Thanks for rating this shop!"
    const val LIST_PROMPT_LIMIT = 24

    val RATING_WORDS = listOf("Select stars", "Poor", "Fair", "Good", "Very good", "Excellent")

    fun isEligible(stage: String?): Boolean =
        stage?.trim()?.uppercase() == ELIGIBLE_STAGE

    fun normalizeRating(dto: OrderRatingDto?): OrderRatingDto? =
        dto?.takeIf { (it.stars ?: 0) > 0 }

    fun ratingWord(stars: Int): String =
        RATING_WORDS[stars.coerceIn(1, 5)]

    fun validateStars(stars: Int): String? =
        if (stars in 1..5) null else MISSING_STARS_MESSAGE

    fun clampComment(value: String): String = value.take(MAX_COMMENT_LENGTH)

    fun buildRequest(stars: Int, comment: String): OrderRatingRequest =
        OrderRatingRequest(stars = stars, comment = comment.trim().ifEmpty { null })

    fun beginEdit(rating: OrderRatingDto?): RatingEditState = RatingEditState(
        stars = rating?.stars ?: 0,
        hover = 0,
        comment = rating?.comment.orEmpty(),
        error = null,
        editing = true
    )

    fun selectStars(state: RatingEditState, stars: Int): RatingEditState {
        val safe = stars.coerceIn(1, 5)
        return state.copy(stars = safe, hover = 0, error = null)
    }

    fun hoverStars(state: RatingEditState, stars: Int): RatingEditState =
        state.copy(hover = stars.coerceIn(0, 5))

    fun updateComment(state: RatingEditState, comment: String): RatingEditState =
        state.copy(comment = clampComment(comment), error = null)

    fun cancelEdit(): RatingEditState = RatingEditState()

    fun submitError(state: RatingEditState): String? = validateStars(state.stars)

    fun savedState(dto: OrderRatingDto?, stars: Int, comment: String): RatingEditState =
        RatingEditState(
            stars = 0,
            hover = 0,
            comment = "",
            error = null,
            editing = false
        )

    /** Row-level prompt rule: failed GET treats the order as rated to avoid false prompts. */
    fun promptVisible(stage: String?, rating: Boolean?): Boolean =
        isEligible(stage) && rating == false

    fun errorMessage(error: Throwable, fallback: String = SAVE_FALLBACK): String =
        WebsiteApiErrorMapper.message(error, fallback)
}
