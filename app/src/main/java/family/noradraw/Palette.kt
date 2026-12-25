package family.noradraw

data class Crayon(val name: String, val argb: Long, val group: String)

private const val reds = "Reds & Pinks"
private const val oranges = "Oranges & Yellows"
private const val greens = "Greens"
private const val blues = "Teals & Blues"
private const val purples = "Purples"
private const val browns = "Browns & Skin Tones"
private const val neutrals = "Neutrals & Metallics"

val crayonPalette: List<Crayon> = listOf(
    Crayon("Berry", 0xFFDB507F, reds),
    Crayon("Peach", 0xFFF4AC89, oranges),
    Crayon("Sun", 0xFFFFCC47, oranges),
    Crayon("Leaf", 0xFF60AA73, greens),
    Crayon("Lagoon", 0xFF39B5AD, blues),
    Crayon("Sky", 0xFF62B2EF, blues),
    Crayon("Blue", 0xFF4B68BB, blues),
    Crayon("Violet", 0xFF9165CC, purples),
    Crayon("Cocoa", 0xFF976548, browns),
    Crayon("Ink", 0xFF3B3141, neutrals),
    Crayon("Cream", 0xFFFFE3BA, neutrals),
    Crayon("Silver", 0xFFAEB8CB, neutrals),
    Crayon("Cherry", 0xFFD32F44, reds),
    Crayon("Fire Engine", 0xFFFF3434, reds),
    Crayon("Watermelon", 0xFFFF6878, reds),
    Crayon("Bubblegum", 0xFFFF98C8, reds),
    Crayon("Rose Petal", 0xFFFFCEDB, reds),
    Crayon("Tangerine", 0xFFFF842B, oranges),
    Crayon("Pumpkin", 0xFFDC651B, oranges),
    Crayon("Lemon", 0xFFFFE939, oranges),
    Crayon("Buttercup", 0xFFFFEC9B, oranges),
    Crayon("Pine", 0xFF256044, greens),
    Crayon("Grass", 0xFF409447, greens),
    Crayon("Lime", 0xFF9BD638, greens),
    Crayon("Mint", 0xFFABEBBF, greens),
    Crayon("Moss", 0xFF7D904B, greens),
    Crayon("Sea Foam", 0xFFABE6DF, blues),
    Crayon("Pool Splash", 0xFF15CEE0, blues),
    Crayon("Ocean", 0xFF137BAC, blues),
    Crayon("Midnight", 0xFF253767, blues),
    Crayon("Ice Blue", 0xFFC7E8FF, blues),
    Crayon("Lilac", 0xFFD7B7F0, purples),
    Crayon("Grape", 0xFF714297, purples),
    Crayon("Orchid", 0xFFCB65C7, purples),
    Crayon("Plum", 0xFF703C72, purples),
    Crayon("Lavender Mist", 0xFFE8DDF8, purples),
    Crayon("Almond", 0xFFF3D1B2, browns),
    Crayon("Honey", 0xFFE1B083, browns),
    Crayon("Caramel", 0xFFC18C65, browns),
    Crayon("Cinnamon", 0xFFAF7457, browns),
    Crayon("Chestnut", 0xFF81533E, browns),
    Crayon("Walnut", 0xFF684437, browns),
    Crayon("Espresso", 0xFF472E27, browns),
    Crayon("Snow", 0xFFFFFFFF, neutrals),
    Crayon("Pebble", 0xFFADAAA5, neutrals),
    Crayon("Slate", 0xFF707883, neutrals),
    Crayon("Charcoal", 0xFF393939, neutrals),
    Crayon("Black", 0xFF000000, neutrals),
    Crayon("Gold", 0xFFD4A73E, neutrals),
    Crayon("Copper", 0xFFB77352, neutrals)
)
