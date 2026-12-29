package com.neerminder.shared.model

object DefaultCatalog {

    /**
     * 21 active default drinks with science-backed water-equivalency hydration factors
     * and unique iconKeys (zero repetitive icons).
     */
    val defaultDrinks: List<DrinkType> = listOf(
        DrinkType("water", "Water", DrinkCategory.WATER, 1.00, 0xFF2B8CEE, "water_drop"),
        DrinkType("coffee", "Coffee", DrinkCategory.TEA_COFFEE, 0.90, 0xFF6B4423, "coffee_beans", caffeineMgPer100Ml = 40.0),
        DrinkType("tea", "Tea", DrinkCategory.TEA_COFFEE, 1.00, 0xFFE09F24, "tea_cup", caffeineMgPer100Ml = 20.0),
        DrinkType("sparkling_water", "Carbonated Water", DrinkCategory.WATER, 1.00, 0xFF38BDF8, "sparkling_bottle"),
        DrinkType("coconut_water", "Coconut Water", DrinkCategory.ELECTROLYTE, 1.20, 0xFFA1785B, "coconut_straw"),
        DrinkType("juice", "Juice", DrinkCategory.JUICE_SMOOTHIE, 1.00, 0xFFF59E0B, "citrus_slice"),
        DrinkType("electrolyte", "Sports Drink", DrinkCategory.ELECTROLYTE, 1.20, 0xFF22C55E, "sports_runner"),
        DrinkType("energy_drink", "Energy Drink", DrinkCategory.SODA, 1.00, 0xFF06B6D4, "energy_bolt", caffeineMgPer100Ml = 32.0),
        DrinkType("protein_shake", "Protein Shake", DrinkCategory.JUICE_SMOOTHIE, 1.00, 0xFF8B95A5, "shaker_bottle"),
        DrinkType("smoothie", "Smoothie", DrinkCategory.JUICE_SMOOTHIE, 1.00, 0xFF52B755, "blender_jar"),
        DrinkType("milk", "Milk", DrinkCategory.DAIRY_PLANT, 1.20, 0xFF94A3B8, "milk_bottle"),
        DrinkType("skim_milk", "Skim Milk", DrinkCategory.DAIRY_PLANT, 1.10, 0xFF7B9EB0, "skim_milk_bottle"),
        DrinkType("hot_chocolate", "Hot Chocolate", DrinkCategory.DAIRY_PLANT, 1.00, 0xFF7C4A32, "hot_cocoa_mug", caffeineMgPer100Ml = 5.0),
        DrinkType("soup", "Soup", DrinkCategory.SOUP, 1.00, 0xFFA89F7A, "soup_bowl"),
        DrinkType("soda", "Soda", DrinkCategory.SODA, 1.00, 0xFF6E574B, "soda_bottle", caffeineMgPer100Ml = 10.0),
        DrinkType("beer", "Beer", DrinkCategory.ALCOHOL, 0.90, 0xFFD4A017, "beer_stein", alcoholAbvPercent = 5.0),
        DrinkType("wine", "Wine", DrinkCategory.ALCOHOL, 0.80, 0xFFB91C1C, "wine_glass", alcoholAbvPercent = 13.0),
        DrinkType("spirits", "Liquor", DrinkCategory.ALCOHOL, 0.50, 0xFFB46927, "liquor_bottle", alcoholAbvPercent = 40.0),
        DrinkType("goat_milk", "Goat Milk", DrinkCategory.DAIRY_PLANT, 1.50, 0xFF9E9D76, "milk_pitcher"),
        DrinkType("kombucha", "Kombucha", DrinkCategory.TEA_COFFEE, 1.20, 0xFFC07A4B, "kombucha_bottle"),
        DrinkType("herbal_tea", "Herbal Tea", DrinkCategory.TEA_COFFEE, 1.10, 0xFF7CB36B, "herbal_mug"),

        // Hidden bonus drinks (users can unhide any of them for FREE in Settings -> Drink Types!)
        DrinkType("lemonade", "Lemonade", DrinkCategory.JUICE_SMOOTHIE, 0.95, 0xFFEAB308, "lemonade_glass", isArchived = true),
        DrinkType("soy_milk", "Soy Milk", DrinkCategory.DAIRY_PLANT, 1.05, 0xFFC2A382, "plant_carton", isArchived = true),
        DrinkType("oat_milk", "Oat Milk", DrinkCategory.DAIRY_PLANT, 1.00, 0xFFD4B483, "plant_carton", isArchived = true),
        DrinkType("almond_milk", "Almond Milk", DrinkCategory.DAIRY_PLANT, 0.95, 0xFFBC986A, "milk_pitcher", isArchived = true),
        DrinkType("espresso", "Espresso", DrinkCategory.TEA_COFFEE, 0.80, 0xFF4A2C1D, "espresso_cup", caffeineMgPer100Ml = 212.0, isArchived = true),
        DrinkType("latte", "Latte", DrinkCategory.TEA_COFFEE, 0.95, 0xFFB07D56, "tall_latte", caffeineMgPer100Ml = 30.0, isArchived = true),
        DrinkType("cappuccino", "Cappuccino", DrinkCategory.TEA_COFFEE, 0.92, 0xFF9E6B47, "hot_cocoa_mug", caffeineMgPer100Ml = 35.0, isArchived = true),
        DrinkType("cold_brew", "Cold Brew", DrinkCategory.TEA_COFFEE, 0.88, 0xFF5C3A21, "iced_glass", caffeineMgPer100Ml = 65.0, isArchived = true),
        DrinkType("green_tea", "Green Tea", DrinkCategory.TEA_COFFEE, 1.00, 0xFF4CAF50, "herbal_mug", caffeineMgPer100Ml = 12.0, isArchived = true),
        DrinkType("black_tea", "Black Tea", DrinkCategory.TEA_COFFEE, 0.95, 0xFF8D5524, "tea_cup", caffeineMgPer100Ml = 20.0, isArchived = true),
        DrinkType("iced_tea", "Iced Tea", DrinkCategory.TEA_COFFEE, 0.95, 0xFFA66E38, "iced_glass", caffeineMgPer100Ml = 15.0, isArchived = true),
        DrinkType("bubble_tea", "Bubble Tea", DrinkCategory.TEA_COFFEE, 0.85, 0xFFC89B7B, "tall_latte", caffeineMgPer100Ml = 18.0, isArchived = true),
        DrinkType("milkshake", "Milkshake", DrinkCategory.DAIRY_PLANT, 0.85, 0xFFEC7A9B, "tall_latte", isArchived = true),
        DrinkType("diet_soda", "Diet Soda", DrinkCategory.SODA, 0.95, 0xFF64748B, "soda_bottle", caffeineMgPer100Ml = 12.0, isArchived = true),
        DrinkType("whiskey", "Whiskey", DrinkCategory.ALCOHOL, 0.50, 0xFF9A5B25, "liquor_bottle", alcoholAbvPercent = 40.0, isArchived = true),
        DrinkType("vodka", "Vodka", DrinkCategory.ALCOHOL, 0.50, 0xFF3B82F6, "liquor_bottle", alcoholAbvPercent = 40.0, isArchived = true),
        DrinkType("margarita", "Margarita", DrinkCategory.ALCOHOL, 0.65, 0xFF84CC16, "cocktail_glass", alcoholAbvPercent = 18.0, isArchived = true),
        DrinkType("mojito", "Mojito", DrinkCategory.ALCOHOL, 0.70, 0xFF22C55E, "iced_glass", alcoholAbvPercent = 13.0, isArchived = true),
        DrinkType("chamomile_tea", "Chamomile Tea", DrinkCategory.TEA_COFFEE, 1.10, 0xFF65A30D, "herbal_mug", isArchived = true)
    )

    val defaultCups: List<CupPreset> = listOf(
        CupPreset(id = "cup_glass", name = "Glass", volumeMl = 295.74, iconKey = "cup_tumbler", defaultDrinkTypeId = "water", sortOrder = 0),
        CupPreset(id = "cup_tea", name = "Tea", volumeMl = 177.44, iconKey = "tea_cup", defaultDrinkTypeId = "tea", sortOrder = 1),
        CupPreset(id = "cup_smoothie", name = "Smoothie", volumeMl = 295.74, iconKey = "blender_jar", defaultDrinkTypeId = "smoothie", sortOrder = 2),
        CupPreset(id = "cup_bottle", name = "Bottle", volumeMl = 500.0, iconKey = "sparkling_bottle", defaultDrinkTypeId = "water", sortOrder = 3)
    )

    fun findDrink(id: String, customDrinks: List<DrinkType> = emptyList()): DrinkType {
        return customDrinks.firstOrNull { it.id == id }
            ?: defaultDrinks.firstOrNull { it.id == id }
            ?: defaultDrinks.first()
    }
}
