package com.example.data.repository

import com.example.data.local.AccountStatus
import com.example.data.local.CommentEntity
import com.example.data.local.CommunityDao
import com.example.data.local.ProfileDao
import com.example.data.local.ReportEntity
import com.example.data.local.UserRole
import java.util.UUID
import kotlinx.coroutines.flow.Flow

class CommunityRepository(
  private val communityDao: CommunityDao,
  private val profileDao: ProfileDao,
  private val minPostIntervalMs: Long = 0L,
) {
  fun observeComments(animeId: Long, episodeNumber: Int?): Flow<List<CommentEntity>> =
    communityDao.observeComments(animeId, episodeNumber)

  fun observeRecentComments(): Flow<List<CommentEntity>> = communityDao.observeRecentComments()

  suspend fun addComment(
    userId: String,
    animeId: Long,
    episodeNumber: Int?,
    content: String,
    isSpoiler: Boolean,
    parentCommentId: String? = null,
  ): Result<CommentEntity> =
    runCatching {
      val clean = content.trim()
      require(clean.length in 2..1000) { "Comment must be 2–1000 characters" }
      val profile = profileDao.getProfileById(userId) ?: error("Sign in to post comments")
      if (profile.accountStatus == AccountStatus.SUSPENDED.name) {
        throw SecurityException("Suspended accounts cannot post comments")
      }
      if (minPostIntervalMs > 0L) {
        val lastAt = communityDao.getLastCommentTimestamp(userId) ?: 0L
        val elapsed = System.currentTimeMillis() - lastAt
        if (lastAt > 0L && elapsed < minPostIntervalMs) {
          val waitSec = ((minPostIntervalMs - elapsed) / 1000L).coerceAtLeast(1L)
          error("Please wait ${waitSec}s before posting another comment")
        }
      }
      val comment =
        CommentEntity(
          id = UUID.randomUUID().toString(),
          userId = profile.id,
          username = profile.username,
          userAvatarUrl = profile.avatarUrl,
          animeId = animeId,
          episodeNumber = episodeNumber,
          content = clean,
          isSpoiler = isSpoiler,
          parentCommentId = parentCommentId,
        )
      communityDao.upsertComment(comment)
      comment
    }

  suspend fun toggleLike(userId: String, commentId: String): Result<Unit> =
    runCatching {
      val comment = communityDao.getCommentById(commentId) ?: error("Comment not found")
      val likedSet =
        comment.likedByCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()
      if (userId in likedSet) {
        likedSet.remove(userId)
      } else {
        likedSet.add(userId)
      }
      communityDao.upsertComment(
        comment.copy(
          likesCount = likedSet.size,
          likedByCsv = likedSet.joinToString(","),
        )
      )
    }

  suspend fun deleteComment(callerUserId: String, commentId: String): Result<Unit> =
    runCatching {
      val comment = communityDao.getCommentById(commentId) ?: error("Comment not found")
      val caller = profileDao.getProfileById(callerUserId) ?: throw SecurityException("Unauthorized")
      if (comment.userId != caller.id && caller.role != UserRole.ADMIN.name) {
        throw SecurityException("Only the comment author or an Admin can delete this comment")
      }
      communityDao.deleteComment(commentId)
    }

  suspend fun reportComment(
    reporterId: String,
    commentId: String,
    reason: String,
  ): Result<Unit> =
    runCatching {
      val cleanReason = reason.trim()
      require(cleanReason.length in 3..300) { "Reason must be 3–300 characters" }
      val profile = profileDao.getProfileById(reporterId) ?: error("Sign in to report comments")
      communityDao.upsertReport(
        ReportEntity(
          id = UUID.randomUUID().toString(),
          commentId = commentId,
          reporterId = profile.id,
          reporterUsername = profile.username,
          reason = cleanReason,
        )
      )
    }
}
