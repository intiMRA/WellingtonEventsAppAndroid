package nz.wellingtonevents.app.burger

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import nz.wellingtonevents.app.network.Location

@Serializable
data class BurgerResponse(
    val burgers: List<BurgerModel>,
    val filters: BurgerFilters,
)

@Serializable
data class BurgerFilters(
    val dietaryRequirements: List<String>,
    val priceRange: PriceRange,
    val beerMatch: List<String>,
    val proteins: List<String>,
)

@Serializable
data class PriceRange(val min: Double, val max: Double)

@Serializable
data class BurgerModel(
    val id: String,
    val name: String,
    val image: String,
    val description: String,
    val price: Double,
    val beerMatchPrice: Double? = null,
    val mealAvailable: String,
    val beerMatch: String,
    val venue: String,
    val coordinates: Location,
    val sidesIncluded: Boolean,
    val mainProtein: String,
    @Serializable(with = DietaryRequirementListSerializer::class)
    val dietaryRequirements: List<DietaryRequirement>,
    val url: String,
)

/** iOS `DietryRequirement`, with its raw strings. */
enum class DietaryRequirement(val rawValue: String) {
    Vegan("Vegan Available"),
    DairyFree("Dairy Free Available"),
    NutFree("Nut Free Available"),
    GlutenFree("Gluten Free Available"),
    Vegetarian("Vegetarian Available"),
    ;

    companion object {
        fun fromRawValue(value: String): DietaryRequirement? = entries.firstOrNull { it.rawValue == value }
    }
}

/** Reads dietary requirements as raw strings and drops the ones the app doesn't know, as iOS does. */
internal object DietaryRequirementListSerializer : KSerializer<List<DietaryRequirement>> {
    private val raw = ListSerializer(String.serializer())
    override val descriptor: SerialDescriptor = raw.descriptor

    override fun deserialize(decoder: Decoder): List<DietaryRequirement> =
        raw.deserialize(decoder).mapNotNull(DietaryRequirement::fromRawValue)

    override fun serialize(encoder: Encoder, value: List<DietaryRequirement>) =
        raw.serialize(encoder, value.map { it.rawValue })
}
