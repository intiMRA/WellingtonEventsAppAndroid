package nz.wellingtonevents.app.filters

import nz.wellingtonevents.app.burger.BurgerModel
import nz.wellingtonevents.app.location.DistanceCalculator
import nz.wellingtonevents.app.network.Location

/** Port of iOS `BurgerFilterIds`. */
enum class BurgerFilterId { Favorited, Search, Distance, DietaryRestrictions, BeerMatches, Price, Protein, SidesIncluded }

/**
 * A selected filter on the burger list (iOS `BurgerFilterObjectProtocol`). Selected filters are ANDed; a
 * multi-value filter matches when any of its values does.
 */
sealed interface BurgerFilter : SelectedFilter<BurgerFilterId> {
    fun matches(burger: BurgerModel): Boolean
}

/** Matches the feed's dietary strings ("Vegan Available") against the burger's. */
data class DietaryRestrictionsFilter(val restrictions: List<String>) : BurgerFilter {
    override val id = BurgerFilterId.DietaryRestrictions
    override fun matches(burger: BurgerModel) = burger.dietaryRequirements.any { it.rawValue in restrictions }
}

data class BeerMatchesFilter(val beerMatches: List<String>) : BurgerFilter {
    override val id = BurgerFilterId.BeerMatches
    override fun matches(burger: BurgerModel) = burger.beerMatch in beerMatches
}

/** Case-sensitive substring match, so "Beef" matches "Wagyu Beef", as on iOS. */
data class ProteinFilter(val proteins: List<String>) : BurgerFilter {
    override val id = BurgerFilterId.Protein
    override fun matches(burger: BurgerModel) = proteins.any { it in burger.mainProtein }
}

data object SidesFilter : BurgerFilter {
    override val id = BurgerFilterId.SidesIncluded
    override fun matches(burger: BurgerModel) = burger.sidesIncluded
}

data class PriceFilter(val maxPrice: Double) : BurgerFilter {
    override val id = BurgerFilterId.Price
    override fun matches(burger: BurgerModel) = burger.price <= maxPrice
}

/** The favourites as they were when the filter was turned on, as iOS snapshots them. */
data class BurgerFavouritesFilter(val favouriteIds: Set<String>) : BurgerFilter {
    override val id = BurgerFilterId.Favorited
    override fun matches(burger: BurgerModel) = burger.id in favouriteIds
}

/** Search narrows and reorders the list in [execute]; as a filter it matches everything. */
data class BurgerSearchFilter(val searchString: String) : BurgerFilter {
    override val id = BurgerFilterId.Search
    override fun matches(burger: BurgerModel) = true

    fun execute(burgers: List<BurgerModel>): List<BurgerModel> =
        burgers.searched(searchString, BurgerModel::id, BurgerModel::name, BurgerModel::venue)
}

/** Burgers within [distanceKm] of [userLocation]; with no user location nothing matches, as on iOS. */
data class BurgerDistanceFilter(
    val distanceKm: Double,
    val userLocation: Location?,
    private val calculator: DistanceCalculator,
) : BurgerFilter {
    override val id = BurgerFilterId.Distance
    override fun matches(burger: BurgerModel) = calculator.isWithin(distanceKm, userLocation, burger.coordinates)
}

/** iOS `applyFilters`: every non-search filter must match, then search narrows and reorders. */
fun List<BurgerModel>.applying(filters: List<BurgerFilter>): List<BurgerModel> {
    val matching = filter { burger -> filters.all { it.id == BurgerFilterId.Search || it.matches(burger) } }
    val search = filters.selectedFilter<BurgerSearchFilter>() ?: return matching
    return search.execute(matching)
}
