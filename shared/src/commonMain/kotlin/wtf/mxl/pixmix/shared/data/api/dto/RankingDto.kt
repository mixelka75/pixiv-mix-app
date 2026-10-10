package wtf.mxl.pixmix.shared.data.api.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * `ranking.php?format=json` returns a flat object (not the standard ajax envelope).
 */
@Serializable
data class RankingResponse(
    val contents: List<RankingItem> = emptyList(),
    val error: Boolean = false,
    val message: String = "",
    val mode: String = "",
    val content: String = "",
    val page: Int = 1,
    @Serializable(with = RankingPageNumberSerializer::class)
    val prev: Int? = null,
    @Serializable(with = RankingPageNumberSerializer::class)
    val next: Int? = null,
    val date: String = "",
    @Serializable(with = RankingDateSerializer::class)
    val prev_date: String? = null,
    @Serializable(with = RankingDateSerializer::class)
    val next_date: String? = null,
    val rank_total: Int = 0,
)

/** Ranking uses a page number for a link and `false` when that link is absent. */
internal object RankingPageNumberSerializer : KSerializer<Int?> {
    override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

    override fun deserialize(decoder: Decoder): Int? {
        val value = (decoder as JsonDecoder).decodeJsonElement()
        if (value == JsonNull || value == JsonPrimitive(false)) return null
        return value.jsonPrimitive.intOrNull
            ?: throw SerializationException("Expected a ranking page number or false")
    }

    override fun serialize(encoder: Encoder, value: Int?) {
        (encoder as JsonEncoder).encodeJsonElement(value?.let(::JsonPrimitive) ?: JsonNull)
    }
}

internal object RankingDateSerializer : KSerializer<String?> {
    override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

    override fun deserialize(decoder: Decoder): String? {
        val value = (decoder as JsonDecoder).decodeJsonElement()
        if (value == JsonNull || value == JsonPrimitive(false)) return null
        val primitive = value.jsonPrimitive
        if (!primitive.isString) throw SerializationException("Expected a ranking date or false")
        return primitive.content
    }

    override fun serialize(encoder: Encoder, value: String?) {
        (encoder as JsonEncoder).encodeJsonElement(value?.let(::JsonPrimitive) ?: JsonNull)
    }
}

@Serializable
data class RankingItem(
    val title: String = "",
    val date: String = "",
    val tags: List<String> = emptyList(),
    val url: String = "",
    val illust_type: String = "0",
    val illust_book_style: String = "0",
    val illust_page_count: String = "1",
    val user_name: String = "",
    val profile_img: String = "",
    val illust_content_type: ContentType = ContentType(),
    val illust_id: Long,
    val width: Int = 0,
    val height: Int = 0,
    val user_id: Long = 0,
    val rank: Int = 0,
    val yes_rank: Int = 0,
    val rating_count: Int = 0,
    val view_count: Int = 0,
    val illust_upload_timestamp: Long = 0,
    val attr: String? = null,
)

@Serializable
data class ContentType(
    val sexual: Int = 0,
    val lo: Boolean = false,
    val grotesque: Boolean = false,
    val violent: Boolean = false,
    val homosexual: Boolean = false,
    val drug: Boolean = false,
    val thoughts: Boolean = false,
    val antisocial: Boolean = false,
    val religion: Boolean = false,
    val original: Boolean = false,
    val furry: Boolean = false,
    val bl: Boolean = false,
    val yuri: Boolean = false,
)
