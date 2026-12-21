package com.huanchengfly.tieba.post.api.models

import androidx.compose.runtime.Immutable
import com.huanchengfly.tieba.post.api.models.protos.Agree
import com.huanchengfly.tieba.post.api.models.protos.Media
import com.huanchengfly.tieba.post.api.models.protos.PbContent
import com.huanchengfly.tieba.post.api.models.protos.SimpleForum
import com.huanchengfly.tieba.post.api.models.protos.ThreadInfo
import com.huanchengfly.tieba.post.api.models.protos.User
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * 话题聚合页的相关贴列表（网页版「吧友热议」用的就是它）。
 *
 * 与关键词搜索不同，这里的贴子是服务端按话题标记挑出来的，因此和话题强相关。
 * 对应接口：`GET /hottopic/browse/getTopicRelateThread`
 *
 * @param sortType 1 = 最热，2 = 最新
 */
@Immutable
@Serializable
data class TopicRelateThreadBean(
    val errno: Int = 0,
    val errmsg: String = "",
    val data: Data? = null,
) {
    @Immutable
    @Serializable
    data class Data(
        @SerialName("thread_list")
        val threadList: List<TopicRelateThread> = emptyList(),
        /**
         * 话题还没有相关贴时服务端返回的是空数组 `[]` 而不是空对象，
         * 直接反序列化成 data class 会抛异常，所以保留原始 JSON 再按字段取值。
         */
        val page: JsonElement? = null,
    ) {
        val hasMore: Boolean
            get() = pageField("has_more") == "1"

        val lastId: Long
            get() = pageField("last_id")?.toLongOrNull() ?: 0L

        private fun pageField(name: String): String? = runCatching {
            (page as? JsonObject)?.get(name)?.jsonPrimitive?.let { it.intOrNull?.toString() ?: it.content }
        }.getOrNull()
    }
}

@Immutable
@Serializable
data class TopicRelateThread(
    val tid: Long = 0L,
    val title: String = "",
    @SerialName("forum_name")
    val forumName: String = "",
    @SerialName("reply_num")
    val replyNum: Int = 0,
    @SerialName("view_num")
    val viewNum: Int = 0,
    @SerialName("last_time_int")
    val lastTimeInt: Int = 0,
    @SerialName("first_post_id")
    val firstPostId: Long = 0L,
    @SerialName("abstract")
    val abstractText: String = "",
    val author: Author? = null,
    val media: List<MediaItem> = emptyList(),
) {
    @Immutable
    @Serializable
    data class Author(
        val id: Long = 0L,
        val name: String = "",
        @SerialName("name_show")
        val nameShow: String = "",
        val portrait: String = "",
        val avatar: String = "",
    ) {
        fun toUser(): User = User(
            id = id,
            name = name,
            nameShow = nameShow,
            // 网页接口两种头像字段都有：portrait 是相对路径，avatar 是完整 URL
            portrait = portrait.ifBlank { avatar },
        )
    }

    @Immutable
    @Serializable
    data class MediaItem(
        val type: String = "",
        val width: String = "",
        val height: String = "",
        @SerialName("water_pic")
        val waterPic: String = "",
        @SerialName("small_pic")
        val smallPic: String = "",
        @SerialName("big_pic")
        val bigPic: String = "",
    ) {
        fun toMedia(postId: Long): Media = Media(
            type = if (type == "pic") 3 else 0,
            bigPic = smallPic,
            srcPic = waterPic,
            width = width.toIntOrNull() ?: 0,
            height = height.toIntOrNull() ?: 0,
            originPic = bigPic.ifBlank { waterPic },
            postId = postId,
        )
    }
}

/**
 * 转成信息流卡片使用的 [ThreadInfo]，好让话题页直接复用 `FeedCard`（正文、图片、吧名、作者、点赞）。
 *
 * 网页接口没有点赞数，这里留空（0），点赞交互仍然走 `opAgreeFlow`。
 */
fun TopicRelateThread.toThreadInfo(): ThreadInfo {
    val pics = media.filter { it.type == "pic" }.map { it.toMedia(firstPostId) }
    return ThreadInfo(
        id = tid,
        threadId = tid,
        title = title,
        replyNum = replyNum,
        viewNum = viewNum,
        lastTime = lastTimeInt.toString(),
        lastTimeInt = lastTimeInt,
        author = author?.toUser(),
        media = pics,
        forumName = forumName,
        forumInfo = SimpleForum(name = forumName),
        firstPostId = firstPostId,
        isNoTitle = if (title.isBlank()) 1 else 0,
        richAbstract = if (abstractText.isBlank()) {
            emptyList()
        } else {
            listOf(PbContent(type = 0, text = abstractText))
        },
        agree = Agree(agreeNum = 0L, hasAgree = 0),
    )
}
