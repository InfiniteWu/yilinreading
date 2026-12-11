package top.jorinedu.yilinreading.navigation

import kotlinx.serialization.Serializable

@Serializable
data object BookshelfDest

@Serializable
data class UnitsDest(val bookId: String)

@Serializable
data class StudyDest(val bookId: String, val unitNo: Int)

@Serializable
data object LoginDest
