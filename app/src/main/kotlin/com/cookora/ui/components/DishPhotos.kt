package com.cookora.ui.components

import androidx.annotation.DrawableRes
import com.cookora.R

/** A photograph of a built-in dish. The Unsplash License does not ask for a credit, the recipe page gives one anyway. */
class DishPhoto(@param:DrawableRes val image: Int, val author: String, page: String) {
    val url = "https://unsplash.com/photos/$page"
}

private val dishPhotos = mapOf(
    "shakshuka" to DishPhoto(R.drawable.photo_shakshuka, "Yoav Aziz", "422N7Nwq5XY"),
    "syrniki" to DishPhoto(R.drawable.photo_syrniki, "Valeriya Avdeeva", "zoCJUIiu32Y"),
    "overnight_oats" to DishPhoto(R.drawable.photo_overnight_oats, "Alisha Hieb", "LzrMzmVWhJw"),
    "avocado_toast" to DishPhoto(R.drawable.photo_avocado_toast, "Imad 786", "w1NiWDrp68M"),
    "french_toast" to DishPhoto(R.drawable.photo_french_toast, "Joseph Gonzalez", "zcUgjyqEwe8"),
    "crepes" to DishPhoto(R.drawable.photo_crepes, "Svitlana", "0MuOPAOFjrc"),
    "apple_porridge" to DishPhoto(R.drawable.photo_apple_porridge, "K8", "4zG050fMarw"),
    "smoothie_bowl" to DishPhoto(R.drawable.photo_smoothie_bowl, "Vicky Ng", "yIh0i6TYGrs"),
    "chicken_noodle_soup" to DishPhoto(R.drawable.photo_chicken_noodle_soup, "Karolina Kołodziejczak", "-m0du_taY4g"),
    "tomato_soup" to DishPhoto(R.drawable.photo_tomato_soup, "Karolina Kołodziejczak", "x7hMzWxZa78"),
    "pumpkin_soup" to DishPhoto(R.drawable.photo_pumpkin_soup, "Cala", "w6ftFbPCs9I"),
    "mushroom_soup" to DishPhoto(R.drawable.photo_mushroom_soup, "Choi sungwoo", "4kFexr8iJuU"),
    "beef_goulash" to DishPhoto(R.drawable.photo_beef_goulash, "Laura Ohlman", "y_7KLDoPlAc"),
    "pork_ramen" to DishPhoto(R.drawable.photo_pork_ramen, "Anna Jakutajc-Wojtalik", "NHEL1M1Cv-A"),
    "carbonara" to DishPhoto(R.drawable.photo_carbonara, "Rob Wicks", "fDLBn8X_IlU"),
    "bolognese" to DishPhoto(R.drawable.photo_bolognese, "Homescreenify", "sA3wymYqyaI"),
    "lasagna" to DishPhoto(R.drawable.photo_lasagna, "Karolina Kołodziejczak", "OSMAK8b74ls"),
    "pizza_margherita" to DishPhoto(R.drawable.photo_pizza_margherita, "Aurélien Lemasson-Théobald", "x00CzBt4Dfk"),
    "mushroom_risotto" to DishPhoto(R.drawable.photo_mushroom_risotto, "Corryn Burtenshaw", "MT_aSIwT-wU"),
    "chicken_curry" to DishPhoto(R.drawable.photo_chicken_curry, "Raman", "sqcH2q7lkvo"),
    "egg_fried_rice" to DishPhoto(R.drawable.photo_egg_fried_rice, "Christopher Alvarenga", "rQX9eVpSFz8"),
    "beef_tacos" to DishPhoto(R.drawable.photo_beef_tacos, "Tai's Captures", "JiRSy0GfqPA"),
    "cheeseburger" to DishPhoto(R.drawable.photo_cheeseburger, "amirali mirhashemian", "MNHQqLNEvow"),
    "chili_con_carne" to DishPhoto(R.drawable.photo_chili_con_carne, "Leanna Myers", "omP-kDbTc8w"),
    "roast_chicken" to DishPhoto(R.drawable.photo_roast_chicken, "Cisco Lin", "YMkX5NjURhk"),
    "schnitzel" to DishPhoto(R.drawable.photo_schnitzel, "Mark König", "MyfbM2QYF4o"),
    "chicken_souvlaki" to DishPhoto(R.drawable.photo_chicken_souvlaki, "Mario Verduzco", "_wDfBXHIjtY"),
    "varenyky" to DishPhoto(R.drawable.photo_varenyky, "Victoria Shes", "mr1o568mdEc"),
    "holubtsi" to DishPhoto(R.drawable.photo_holubtsi, "Karolina Kołodziejczak", "pgOIplh_jcg"),
    "deruny" to DishPhoto(R.drawable.photo_deruny, "tommao wang", "Dut3u5zJ0vE"),
    "ratatouille" to DishPhoto(R.drawable.photo_ratatouille, "Marjan Sadeghi", "3vDJ--i7w88"),
    "stuffed_peppers" to DishPhoto(R.drawable.photo_stuffed_peppers, "Compagnons", "OWVF8-s-RYs"),
    "hummus" to DishPhoto(R.drawable.photo_hummus, "Ludovic Avice", "yr-sW_x9aHk"),
    "caesar_salad" to DishPhoto(R.drawable.photo_caesar_salad, "Monika Grabkowska", "pCxJvSeSB5A"),
    "brownies" to DishPhoto(R.drawable.photo_brownies, "Anna Przepiorka", "LjtviHokbr4"),
    "apple_pie" to DishPhoto(R.drawable.photo_apple_pie, "stephanie monfette", "FdqwmqKudOs"),
    "tiramisu" to DishPhoto(R.drawable.photo_tiramisu, "Jay", "Rjc0kwgs1ps"),
    "banana_bread" to DishPhoto(R.drawable.photo_banana_bread, "Cody Chan", "a0fBbS8RZAo"),
    "creamy_mushroom_pasta" to DishPhoto(R.drawable.photo_creamy_mushroom_pasta, "engin akyurt", "o7KD3rwAcVI"),
    "garlic_noodles" to DishPhoto(R.drawable.photo_garlic_noodles, "Mustafa Fatemi", "pT_xSJPAW-4"),
    "classic_cheesecake" to DishPhoto(R.drawable.photo_classic_cheesecake, "Kelsey Todd", "O5_Y3BmTl5Y"),
    "honey_salmon" to DishPhoto(R.drawable.photo_honey_salmon, "Camara Negra", "RZV1-tNbHy4"),
    "cherry_tomato_pasta" to DishPhoto(R.drawable.photo_cherry_tomato_pasta, "Filipp Romanovski", "4HnWRpLmRKk"),
    "chicken_rice_bowl" to DishPhoto(R.drawable.photo_chicken_rice_bowl, "James Frewin", "CzD0EHabuzE"),
    "fluffy_pancakes" to DishPhoto(R.drawable.photo_fluffy_pancakes, "Tatiana Rodriguez", "iuKj0rRRddA"),
    "spinach_omelette" to DishPhoto(R.drawable.photo_spinach_omelette, "Melissia Ohol", "ll--JgIgKb8"),
    "borscht" to DishPhoto(R.drawable.photo_borscht, "Anna Bratiychuk", "fgc7Ulvmn-0"),
    "lentil_soup" to DishPhoto(R.drawable.photo_lentil_soup, "Jezebel Rose", "KGw62KtHzxA"),
    "greek_salad" to DishPhoto(R.drawable.photo_greek_salad, "Loes Klinker", "JXcgx_U7eh4"),
)

/** Null for AI recipes and for the dishes that have only a render. */
fun dishPhoto(recipeId: String): DishPhoto? = dishPhotos[recipeId]
