import SwiftUI

public struct DrinkIconOption: Identifiable, Hashable, Sendable {
    public let id: String
    public let name: String
    public let keywords: String

    public init(id: String, name: String, keywords: String) {
        self.id = id
        self.name = name
        self.keywords = keywords
    }
}

/// 100% Original, distinct vector drink icons + curated SF Symbol library so every beverage
/// has its own soulful silhouette (coffee beans, coconut with straw, citrus wheel, beer stein, etc.).
public struct OriginalDrinkIcon: View {
    public let iconKey: String
    public let color: Color
    public var size: CGFloat = 24
    public var monochromeWhite: Bool = false

    public static let quickIconKeys: [String] = [
        "water_drop", "coffee_beans", "tea_cup", "citrus_slice", "sparkling_bottle",
        "blender_jar", "soda_bottle", "sports_runner", "beer_stein", "wine_glass"
    ]

    public static let fullIconCatalog: [DrinkIconOption] = [
        // 28 Custom Drawn Original Beverage Vectors
        DrinkIconOption(id: "water_drop", name: "Water Drop", keywords: "water drop hydration pure"),
        DrinkIconOption(id: "cup_tumbler", name: "Water Glass", keywords: "water glass tumbler cup"),
        DrinkIconOption(id: "coffee_beans", name: "Coffee Beans", keywords: "coffee espresso roast caffeine bean"),
        DrinkIconOption(id: "tea_cup", name: "Teacup", keywords: "tea teacup hot saucer bag"),
        DrinkIconOption(id: "sparkling_bottle", name: "Sparkling Bottle", keywords: "sparkling carbonated fizz soda water bottle"),
        DrinkIconOption(id: "coconut_straw", name: "Coconut", keywords: "coconut tropical straw water"),
        DrinkIconOption(id: "citrus_slice", name: "Citrus", keywords: "juice orange lemon lime citrus fruit"),
        DrinkIconOption(id: "sports_runner", name: "Sports Bottle", keywords: "sports electrolyte gym workout squeeze bottle"),
        DrinkIconOption(id: "energy_bolt", name: "Energy Can", keywords: "energy drink bolt lightning can caffeine"),
        DrinkIconOption(id: "shaker_bottle", name: "Protein Shaker", keywords: "protein shake gym shaker bottle"),
        DrinkIconOption(id: "blender_jar", name: "Smoothie Cup", keywords: "smoothie blender shake straw dome"),
        DrinkIconOption(id: "milk_bottle", name: "Milk Bottle", keywords: "milk dairy bottle glass cream"),
        DrinkIconOption(id: "skim_milk_bottle", name: "Milk Carton", keywords: "skim milk carton dairy"),
        DrinkIconOption(id: "hot_cocoa_mug", name: "Hot Cocoa Mug", keywords: "hot chocolate cocoa marshmallow mug cappuccino"),
        DrinkIconOption(id: "soup_bowl", name: "Soup Bowl", keywords: "soup broth ramen stew bowl spoon"),
        DrinkIconOption(id: "soda_bottle", name: "Soda Bottle", keywords: "soda cola pop bottle soft drink"),
        DrinkIconOption(id: "beer_stein", name: "Beer Stein", keywords: "beer ale lager mug foam alcohol"),
        DrinkIconOption(id: "wine_glass", name: "Wine Glass", keywords: "wine red white rose alcohol stem"),
        DrinkIconOption(id: "liquor_bottle", name: "Spirits Bottle", keywords: "liquor whiskey vodka gin rum spirits alcohol"),
        DrinkIconOption(id: "milk_pitcher", name: "Milk Pitcher", keywords: "goat milk pitcher jug cream almond"),
        DrinkIconOption(id: "kombucha_bottle", name: "Kombucha", keywords: "kombucha fermented probiotic bottle leaf"),
        DrinkIconOption(id: "herbal_mug", name: "Herbal Tea", keywords: "herbal green chamomile mint tea leaf mug"),
        DrinkIconOption(id: "lemonade_glass", name: "Lemonade", keywords: "lemonade citrus iced glass straw"),
        DrinkIconOption(id: "plant_carton", name: "Plant Milk", keywords: "soy oat almond plant milk vegan carton"),
        DrinkIconOption(id: "espresso_cup", name: "Espresso", keywords: "espresso shot demitasse coffee"),
        DrinkIconOption(id: "tall_latte", name: "Latte Glass", keywords: "latte macchiato boba bubble tea milkshake"),
        DrinkIconOption(id: "iced_glass", name: "Iced Drink", keywords: "iced coffee cold brew iced tea mojito ice"),
        DrinkIconOption(id: "cocktail_glass", name: "Cocktail", keywords: "cocktail margarita martini alcohol"),

        // 32 Additional Curated SF Symbol Icons (Beverages, Wellness, Fitness, Nature)
        DrinkIconOption(id: "sf:waterbottle.fill", name: "Hydro Bottle", keywords: "water bottle flask hydro"),
        DrinkIconOption(id: "sf:cup.and.saucer.fill", name: "Cafe Cup", keywords: "coffee cafe saucer cup"),
        DrinkIconOption(id: "sf:cup.and.heat.waves.fill", name: "Hot Brew", keywords: "hot tea coffee steam warm"),
        DrinkIconOption(id: "sf:mug.fill", name: "Classic Mug", keywords: "mug coffee cocoa beer"),
        DrinkIconOption(id: "sf:takeoutbag.and.cup.and.straw.fill", name: "Takeout Cup", keywords: "to go cup straw boba smoothie"),
        DrinkIconOption(id: "sf:wineglass.fill", name: "Goblet", keywords: "wine cocktail glass"),
        DrinkIconOption(id: "sf:drop.halffull", name: "Half Drop", keywords: "water drop hydration"),
        DrinkIconOption(id: "sf:drop.triangle.fill", name: "Pure Drop", keywords: "water pure filter"),
        DrinkIconOption(id: "sf:water.waves", name: "Ocean Waves", keywords: "water wave ocean hydration"),
        DrinkIconOption(id: "sf:bolt.fill", name: "Lightning", keywords: "energy bolt caffeine preworkout"),
        DrinkIconOption(id: "sf:flame.fill", name: "Thermal", keywords: "hot spicy warm ginger metabolism"),
        DrinkIconOption(id: "sf:snowflake", name: "Chilled Ice", keywords: "cold ice iced slushie winter"),
        DrinkIconOption(id: "sf:leaf.fill", name: "Botanical Leaf", keywords: "herbal matcha green tea vegan organic"),
        DrinkIconOption(id: "sf:leaf.circle.fill", name: "Matcha", keywords: "matcha green leaf tea detox"),
        DrinkIconOption(id: "sf:carrot.fill", name: "Veggie Juice", keywords: "carrot vegetable green juice smoothie"),
        DrinkIconOption(id: "sf:sun.max.fill", name: "Sunshine", keywords: "morning orange vitamin citrus"),
        DrinkIconOption(id: "sf:moon.stars.fill", name: "Night Tea", keywords: "sleep chamomile night tea"),
        DrinkIconOption(id: "sf:sunrise.fill", name: "Morning", keywords: "morning breakfast coffee"),
        DrinkIconOption(id: "sf:sparkles", name: "Effervescent", keywords: "sparkling seltzer fizz tonic"),
        DrinkIconOption(id: "sf:figure.run", name: "Runner", keywords: "sports running hydration electrolyte"),
        DrinkIconOption(id: "sf:figure.walk", name: "Walker", keywords: "walk daily hydration"),
        DrinkIconOption(id: "sf:figure.yoga", name: "Yoga", keywords: "yoga wellness herbal mindfulness"),
        DrinkIconOption(id: "sf:figure.outdoor.cycle", name: "Cycling", keywords: "cycling sports bottle electrolyte"),
        DrinkIconOption(id: "sf:dumbbell.fill", name: "Gym", keywords: "protein gym workout creatine shake"),
        DrinkIconOption(id: "sf:heart.fill", name: "Heart Health", keywords: "heart wellness healthy"),
        DrinkIconOption(id: "sf:star.fill", name: "Favorite", keywords: "favorite star special custom"),
        DrinkIconOption(id: "sf:trophy.fill", name: "Champion", keywords: "sports goal winner"),
        DrinkIconOption(id: "sf:flask.fill", name: "Elixir", keywords: "supplement electrolyte tonic elixir"),
        DrinkIconOption(id: "sf:pills.fill", name: "Electrolytes", keywords: "vitamin supplement electrolytes"),
        DrinkIconOption(id: "sf:fork.knife", name: "Meal Drink", keywords: "meal soup broth dining"),
        DrinkIconOption(id: "sf:birthday.cake.fill", name: "Treat", keywords: "milkshake dessert sweet treat"),
        DrinkIconOption(id: "sf:cloud.drizzle.fill", name: "Rainwater", keywords: "rain fresh water crisp")
    ]

    public init(iconKey: String, color: Color, size: CGFloat = 24, monochromeWhite: Bool = false) {
        self.iconKey = iconKey
        self.color = color
        self.size = size
        self.monochromeWhite = monochromeWhite
    }

    public var body: some View {
        if iconKey.hasPrefix("sf:") {
            let symbolName = String(iconKey.dropFirst(3))
            Image(systemName: symbolName)
                .font(.system(size: size * 0.78, weight: .semibold))
                .foregroundStyle(monochromeWhite ? Color.white : color)
                .frame(width: size, height: size)
        } else {
            vectorBody
        }
    }

    private var vectorBody: some View {
        Canvas { ctx, sz in
            let w = sz.width
            let h = sz.height
            let primary = monochromeWhite ? Color.white : color
            let soft = monochromeWhite ? Color.white.opacity(0.32) : color.opacity(0.24)
            let detail = monochromeWhite ? Color.white.opacity(0.85) : Color.white.opacity(0.92)
            let line = max(1.3, min(w, h) * 0.068)
            let stroke = StrokeStyle(lineWidth: line, lineCap: .round, lineJoin: .round)

            func pt(_ x: CGFloat, _ y: CGFloat) -> CGPoint { CGPoint(x: x * w, y: y * h) }

            switch iconKey {
            case "water_drop", "drop":
                var drop = Path()
                drop.move(to: pt(0.50, 0.08))
                drop.addCurve(to: pt(0.82, 0.62), control1: pt(0.64, 0.28), control2: pt(0.84, 0.46))
                drop.addCurve(to: pt(0.50, 0.92), control1: pt(0.80, 0.82), control2: pt(0.67, 0.92))
                drop.addCurve(to: pt(0.18, 0.62), control1: pt(0.33, 0.92), control2: pt(0.20, 0.82))
                drop.addCurve(to: pt(0.50, 0.08), control1: pt(0.16, 0.46), control2: pt(0.36, 0.28))
                drop.closeSubpath()
                ctx.fill(drop, with: .color(primary))

                var shine = Path()
                shine.move(to: pt(0.35, 0.56))
                shine.addQuadCurve(to: pt(0.45, 0.78), control: pt(0.32, 0.72))
                ctx.stroke(shine, with: .color(detail), style: StrokeStyle(lineWidth: line * 1.15, lineCap: .round))

            case "coffee_beans", "coffee":
                // Pair of angled roasted coffee beans with S-curve center creases
                drawCoffeeBean(ctx: &ctx, center: pt(0.38, 0.44), rx: w * 0.22, ry: h * 0.30, angle: -0.45, fill: primary, crease: detail, lineWidth: line)
                drawCoffeeBean(ctx: &ctx, center: pt(0.65, 0.62), rx: w * 0.20, ry: h * 0.27, angle: 0.52, fill: primary.opacity(0.88), crease: detail, lineWidth: line)

            case "tea_cup", "tea":
                // Rounded teacup with handle, saucer & hanging tea bag tag
                var cup = Path()
                cup.move(to: pt(0.16, 0.36))
                cup.addLine(to: pt(0.72, 0.36))
                cup.addCurve(to: pt(0.44, 0.78), control1: pt(0.72, 0.64), control2: pt(0.60, 0.78))
                cup.addCurve(to: pt(0.16, 0.36), control1: pt(0.28, 0.78), control2: pt(0.16, 0.64))
                cup.closeSubpath()
                ctx.fill(cup, with: .color(primary))

                var handle = Path()
                handle.move(to: pt(0.70, 0.43))
                handle.addCurve(to: pt(0.70, 0.64), control1: pt(0.90, 0.42), control2: pt(0.90, 0.65))
                ctx.stroke(handle, with: .color(primary), style: StrokeStyle(lineWidth: line * 1.25, lineCap: .round))

                // Saucer
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.14, y: h * 0.81, width: w * 0.62, height: h * 0.08), cornerRadius: h * 0.04), with: .color(primary.opacity(0.72)))

                // Tea bag string & tag
                var string = Path()
                string.move(to: pt(0.46, 0.36))
                string.addLine(to: pt(0.46, 0.50))
                ctx.stroke(string, with: .color(detail), style: StrokeStyle(lineWidth: line * 0.8, lineCap: .round))
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.39, y: h * 0.50, width: w * 0.14, height: h * 0.14), cornerRadius: 2), with: .color(detail))

                // Steam wisps
                for sx in [0.32, 0.52] as [CGFloat] {
                    var steam = Path()
                    steam.move(to: pt(sx, 0.28))
                    steam.addQuadCurve(to: pt(sx + 0.04, 0.14), control: pt(sx - 0.05, 0.21))
                    ctx.stroke(steam, with: .color(primary.opacity(0.65)), style: StrokeStyle(lineWidth: line * 0.85, lineCap: .round))
                }

            case "sparkling_bottle", "sparkles":
                // Tall glass sparkling bottle with rising fizz bubbles
                var bottle = Path()
                bottle.move(to: pt(0.42, 0.10))
                bottle.addLine(to: pt(0.58, 0.10))
                bottle.addLine(to: pt(0.58, 0.26))
                bottle.addQuadCurve(to: pt(0.72, 0.42), control: pt(0.72, 0.30))
                bottle.addLine(to: pt(0.72, 0.86))
                bottle.addQuadCurve(to: pt(0.64, 0.92), control: pt(0.72, 0.92))
                bottle.addLine(to: pt(0.36, 0.92))
                bottle.addQuadCurve(to: pt(0.28, 0.86), control: pt(0.28, 0.92))
                bottle.addLine(to: pt(0.28, 0.42))
                bottle.addQuadCurve(to: pt(0.42, 0.26), control: pt(0.28, 0.30))
                bottle.closeSubpath()
                ctx.fill(bottle, with: .color(primary))
                // Cap
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.39, y: h * 0.06, width: w * 0.22, height: h * 0.07), cornerRadius: 2), with: .color(primary.opacity(0.72)))
                // Fizz bubbles
                for (bx, by, br) in [(0.44, 0.72, 0.06), (0.57, 0.62, 0.05), (0.48, 0.50, 0.045), (0.55, 0.78, 0.035)] as [(CGFloat, CGFloat, CGFloat)] {
                    ctx.fill(Path(ellipseIn: CGRect(x: (bx - br) * w, y: (by - br) * h, width: br * 2 * w, height: br * 2 * h)), with: .color(detail))
                }

            case "coconut_straw":
                // Straw emerging from halved tropical coconut
                var straw = Path()
                straw.move(to: pt(0.54, 0.44))
                straw.addLine(to: pt(0.67, 0.14))
                straw.addLine(to: pt(0.84, 0.14))
                ctx.stroke(straw, with: .color(primary.opacity(0.78)), style: StrokeStyle(lineWidth: line * 1.4, lineCap: .round, lineJoin: .round))

                // Outer coconut shell bowl
                var shell = Path()
                shell.move(to: pt(0.14, 0.46))
                shell.addCurve(to: pt(0.50, 0.90), control1: pt(0.14, 0.76), control2: pt(0.30, 0.90))
                shell.addCurve(to: pt(0.86, 0.46), control1: pt(0.70, 0.90), control2: pt(0.86, 0.76))
                shell.closeSubpath()
                ctx.fill(shell, with: .color(primary))

                // White coconut flesh top rim
                let rim = CGRect(x: w * 0.14, y: h * 0.36, width: w * 0.72, height: h * 0.22)
                ctx.fill(Path(ellipseIn: rim), with: .color(primary.opacity(0.35)))
                ctx.stroke(Path(ellipseIn: rim), with: .color(primary), style: stroke)
                let innerWater = CGRect(x: w * 0.23, y: h * 0.41, width: w * 0.54, height: h * 0.12)
                ctx.fill(Path(ellipseIn: innerWater), with: .color(detail))

            case "citrus_slice", "citrus":
                // Bright citrus wheel with 6 radial wedges
                let outer = CGRect(x: w * 0.10, y: h * 0.10, width: w * 0.80, height: h * 0.80)
                ctx.fill(Path(ellipseIn: outer), with: .color(primary))
                let inner = CGRect(x: w * 0.18, y: h * 0.18, width: w * 0.64, height: h * 0.64)
                ctx.stroke(Path(ellipseIn: inner), with: .color(detail), style: StrokeStyle(lineWidth: line * 1.05))
                let cx = w * 0.50, cy = h * 0.50, r = w * 0.31
                for i in 0..<6 {
                    let a = CGFloat(i) * (.pi / 3.0)
                    var spoke = Path()
                    spoke.move(to: CGPoint(x: cx, y: cy))
                    spoke.addLine(to: CGPoint(x: cx + cos(a) * r, y: cy + sin(a) * r))
                    ctx.stroke(spoke, with: .color(detail), style: StrokeStyle(lineWidth: line * 0.95, lineCap: .round))
                }
                ctx.fill(Path(ellipseIn: CGRect(x: cx - w * 0.06, y: cy - h * 0.06, width: w * 0.12, height: h * 0.12)), with: .color(detail))

            case "sports_runner":
                // Athletic squeeze bottle with sports cap & grip notches
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.42, y: h * 0.07, width: w * 0.16, height: h * 0.10), cornerRadius: 2), with: .color(primary.opacity(0.75)))
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.32, y: h * 0.16, width: w * 0.36, height: h * 0.10), cornerRadius: 3), with: .color(primary))
                var body = Path()
                body.move(to: pt(0.30, 0.28))
                body.addLine(to: pt(0.70, 0.28))
                body.addLine(to: pt(0.74, 0.44))
                body.addLine(to: pt(0.68, 0.52))
                body.addLine(to: pt(0.73, 0.60))
                body.addLine(to: pt(0.72, 0.88))
                body.addQuadCurve(to: pt(0.64, 0.93), control: pt(0.72, 0.93))
                body.addLine(to: pt(0.36, 0.93))
                body.addQuadCurve(to: pt(0.28, 0.88), control: pt(0.28, 0.93))
                body.addLine(to: pt(0.27, 0.60))
                body.addLine(to: pt(0.32, 0.52))
                body.addLine(to: pt(0.26, 0.44))
                body.closeSubpath()
                ctx.fill(body, with: .color(primary))
                // Sport stripes
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.36, y: h * 0.66, width: w * 0.28, height: h * 0.07), cornerRadius: 2), with: .color(detail))

            case "energy_bolt", "bolt":
                // Slim energy drink can with crisp lightning bolt
                let canRect = CGRect(x: w * 0.26, y: h * 0.14, width: w * 0.48, height: h * 0.76)
                ctx.fill(Path(roundedRect: canRect, cornerRadius: w * 0.10), with: .color(primary))
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.32, y: h * 0.08, width: w * 0.36, height: h * 0.08), cornerRadius: 2), with: .color(primary.opacity(0.68)))
                var bolt = Path()
                bolt.move(to: pt(0.55, 0.28))
                bolt.addLine(to: pt(0.38, 0.54))
                bolt.addLine(to: pt(0.50, 0.54))
                bolt.addLine(to: pt(0.45, 0.76))
                bolt.addLine(to: pt(0.63, 0.48))
                bolt.addLine(to: pt(0.51, 0.48))
                bolt.closeSubpath()
                ctx.fill(bolt, with: .color(detail))

            case "shaker_bottle":
                // Protein shaker cup with angled lid, flip spout & measure lines
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.24, y: h * 0.16, width: w * 0.52, height: h * 0.12), cornerRadius: 4), with: .color(primary.opacity(0.75)))
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.36, y: h * 0.08, width: w * 0.20, height: h * 0.10), cornerRadius: 3), with: .color(primary))
                var shaker = Path()
                shaker.move(to: pt(0.26, 0.30))
                shaker.addLine(to: pt(0.74, 0.30))
                shaker.addLine(to: pt(0.67, 0.90))
                shaker.addLine(to: pt(0.33, 0.90))
                shaker.closeSubpath()
                ctx.fill(shaker, with: .color(primary))
                for y in [0.46, 0.58, 0.70] as [CGFloat] {
                    var tick = Path()
                    tick.move(to: pt(0.44, y))
                    tick.addLine(to: pt(0.60, y))
                    ctx.stroke(tick, with: .color(detail), style: StrokeStyle(lineWidth: line * 0.9, lineCap: .round))
                }

            case "blender_jar", "blender":
                // Smoothie cup with dome lid & wide straw
                var straw = Path()
                straw.move(to: pt(0.50, 0.32))
                straw.addLine(to: pt(0.62, 0.08))
                ctx.stroke(straw, with: .color(primary), style: StrokeStyle(lineWidth: line * 1.45, lineCap: .round))

                var dome = Path()
                dome.addArc(center: pt(0.50, 0.36), radius: w * 0.26, startAngle: .degrees(180), endAngle: .degrees(0), clockwise: false)
                dome.closeSubpath()
                ctx.fill(dome, with: .color(primary.opacity(0.48)))
                ctx.stroke(dome, with: .color(primary), style: stroke)

                var cup = Path()
                cup.move(to: pt(0.24, 0.38))
                cup.addLine(to: pt(0.76, 0.38))
                cup.addLine(to: pt(0.66, 0.90))
                cup.addLine(to: pt(0.34, 0.90))
                cup.closeSubpath()
                ctx.fill(cup, with: .color(primary))

                var wave = Path()
                wave.move(to: pt(0.30, 0.62))
                wave.addCurve(to: pt(0.70, 0.62), control1: pt(0.42, 0.54), control2: pt(0.58, 0.70))
                ctx.stroke(wave, with: .color(detail), style: stroke)

            case "milk_bottle", "milk":
                // Classic vintage milk bottle with lip rim
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.34, y: h * 0.08, width: w * 0.32, height: h * 0.08), cornerRadius: 3), with: .color(primary.opacity(0.78)))
                var b = Path()
                b.move(to: pt(0.38, 0.16))
                b.addLine(to: pt(0.62, 0.16))
                b.addLine(to: pt(0.62, 0.30))
                b.addCurve(to: pt(0.74, 0.46), control1: pt(0.62, 0.36), control2: pt(0.74, 0.38))
                b.addLine(to: pt(0.74, 0.86))
                b.addQuadCurve(to: pt(0.66, 0.92), control: pt(0.74, 0.92))
                b.addLine(to: pt(0.34, 0.92))
                b.addQuadCurve(to: pt(0.26, 0.86), control: pt(0.26, 0.92))
                b.addLine(to: pt(0.26, 0.46))
                b.addCurve(to: pt(0.38, 0.30), control1: pt(0.26, 0.38), control2: pt(0.38, 0.36))
                b.closeSubpath()
                ctx.fill(b, with: .color(primary))
                // Cream droplet badge in center
                var d = Path()
                d.move(to: pt(0.50, 0.50))
                d.addCurve(to: pt(0.60, 0.68), control1: pt(0.56, 0.58), control2: pt(0.61, 0.63))
                d.addCurve(to: pt(0.50, 0.76), control1: pt(0.59, 0.74), control2: pt(0.54, 0.76))
                d.addCurve(to: pt(0.40, 0.68), control1: pt(0.46, 0.76), control2: pt(0.41, 0.74))
                d.addCurve(to: pt(0.50, 0.50), control1: pt(0.39, 0.63), control2: pt(0.44, 0.58))
                ctx.fill(d, with: .color(detail))

            case "skim_milk_bottle":
                // Gable-top skim milk carton with crisp folded top
                var roof = Path()
                roof.move(to: pt(0.30, 0.14))
                roof.addLine(to: pt(0.70, 0.14))
                roof.addLine(to: pt(0.76, 0.32))
                roof.addLine(to: pt(0.24, 0.32))
                roof.closeSubpath()
                ctx.fill(roof, with: .color(primary.opacity(0.72)))
                let base = CGRect(x: w * 0.24, y: h * 0.32, width: w * 0.52, height: h * 0.58)
                ctx.fill(Path(roundedRect: base, cornerRadius: 4), with: .color(primary))
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.30, y: h * 0.52, width: w * 0.40, height: h * 0.14), cornerRadius: 3), with: .color(detail))

            case "hot_cocoa_mug", "mug":
                // Cozy hot chocolate mug with whipped cream mound
                ctx.fill(Path(ellipseIn: CGRect(x: w * 0.22, y: h * 0.18, width: w * 0.48, height: h * 0.24)), with: .color(primary.opacity(0.48)))
                ctx.fill(Path(ellipseIn: CGRect(x: w * 0.32, y: h * 0.10, width: w * 0.28, height: h * 0.18)), with: .color(primary.opacity(0.72)))

                let mugRect = CGRect(x: w * 0.20, y: h * 0.34, width: w * 0.52, height: h * 0.54)
                ctx.fill(Path(roundedRect: mugRect, cornerRadius: w * 0.10), with: .color(primary))
                var handle = Path()
                handle.move(to: pt(0.72, 0.44))
                handle.addCurve(to: pt(0.72, 0.72), control1: pt(0.92, 0.44), control2: pt(0.92, 0.72))
                ctx.stroke(handle, with: .color(primary), style: StrokeStyle(lineWidth: line * 1.35, lineCap: .round))
                // Marshmallows
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.30, y: h * 0.42, width: w * 0.12, height: h * 0.10), cornerRadius: 2), with: .color(detail))
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.48, y: h * 0.44, width: w * 0.12, height: h * 0.10), cornerRadius: 2), with: .color(detail))

            case "soup_bowl", "bowl":
                // Warm soup bowl with spoon & steam curls
                var spoon = Path()
                spoon.move(to: pt(0.58, 0.46))
                spoon.addLine(to: pt(0.84, 0.18))
                ctx.stroke(spoon, with: .color(primary.opacity(0.78)), style: StrokeStyle(lineWidth: line * 1.45, lineCap: .round))

                var bowl = Path()
                bowl.move(to: pt(0.12, 0.46))
                bowl.addLine(to: pt(0.88, 0.46))
                bowl.addCurve(to: pt(0.50, 0.86), control1: pt(0.86, 0.74), control2: pt(0.68, 0.86))
                bowl.addCurve(to: pt(0.12, 0.46), control1: pt(0.32, 0.86), control2: pt(0.14, 0.74))
                bowl.closeSubpath()
                ctx.fill(bowl, with: .color(primary))
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.34, y: h * 0.84, width: w * 0.32, height: h * 0.08), cornerRadius: 3), with: .color(primary.opacity(0.8)))

                for sx in [0.30, 0.46] as [CGFloat] {
                    var st = Path()
                    st.move(to: pt(sx, 0.38))
                    st.addQuadCurve(to: pt(sx + 0.04, 0.20), control: pt(sx - 0.05, 0.29))
                    ctx.stroke(st, with: .color(primary.opacity(0.65)), style: StrokeStyle(lineWidth: line * 0.95, lineCap: .round))
                }

            case "soda_bottle", "can":
                // Classic contoured soda bottle with cinched waist & label
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.41, y: h * 0.06, width: w * 0.18, height: h * 0.07), cornerRadius: 2), with: .color(primary.opacity(0.78)))
                var soda = Path()
                soda.move(to: pt(0.43, 0.14))
                soda.addLine(to: pt(0.57, 0.14))
                soda.addCurve(to: pt(0.72, 0.46), control1: pt(0.60, 0.28), control2: pt(0.74, 0.34))
                soda.addCurve(to: pt(0.66, 0.64), control1: pt(0.70, 0.54), control2: pt(0.65, 0.58))
                soda.addCurve(to: pt(0.71, 0.88), control1: pt(0.68, 0.72), control2: pt(0.73, 0.80))
                soda.addQuadCurve(to: pt(0.50, 0.93), control: pt(0.64, 0.94))
                soda.addQuadCurve(to: pt(0.29, 0.88), control: pt(0.36, 0.94))
                soda.addCurve(to: pt(0.34, 0.64), control1: pt(0.27, 0.80), control2: pt(0.32, 0.72))
                soda.addCurve(to: pt(0.28, 0.46), control1: pt(0.35, 0.58), control2: pt(0.30, 0.54))
                soda.addCurve(to: pt(0.43, 0.14), control1: pt(0.26, 0.34), control2: pt(0.40, 0.28))
                soda.closeSubpath()
                ctx.fill(soda, with: .color(primary))
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.33, y: h * 0.52, width: w * 0.34, height: h * 0.12), cornerRadius: 2), with: .color(detail))

            case "beer_stein", "beer":
                // Foamy beer mug with handle & vertical flutes
                let stein = CGRect(x: w * 0.20, y: h * 0.32, width: w * 0.50, height: h * 0.58)
                ctx.fill(Path(roundedRect: stein, cornerRadius: w * 0.08), with: .color(primary))
                var handle = Path()
                handle.move(to: pt(0.70, 0.42))
                handle.addCurve(to: pt(0.70, 0.76), control1: pt(0.90, 0.42), control2: pt(0.90, 0.76))
                ctx.stroke(handle, with: .color(primary), style: StrokeStyle(lineWidth: line * 1.35, lineCap: .round))
                // Scalloped foam cloud top
                for (fx, fy, fr) in [(0.30, 0.28, 0.11), (0.45, 0.22, 0.13), (0.60, 0.27, 0.11)] as [(CGFloat, CGFloat, CGFloat)] {
                    ctx.fill(Path(ellipseIn: CGRect(x: (fx - fr) * w, y: (fy - fr) * h, width: fr * 2 * w, height: fr * 2 * h)), with: .color(primary.opacity(0.45)))
                }
                for vx in [0.35, 0.53] as [CGFloat] {
                    var flute = Path()
                    flute.move(to: pt(vx, 0.46))
                    flute.addLine(to: pt(vx, 0.78))
                    ctx.stroke(flute, with: .color(detail), style: StrokeStyle(lineWidth: line * 0.9, lineCap: .round))
                }

            case "wine_glass", "wine":
                // Stemmed wine glass with liquid level
                var bowl = Path()
                bowl.move(to: pt(0.28, 0.12))
                bowl.addLine(to: pt(0.72, 0.12))
                bowl.addCurve(to: pt(0.50, 0.58), control1: pt(0.76, 0.42), control2: pt(0.65, 0.58))
                bowl.addCurve(to: pt(0.28, 0.12), control1: pt(0.35, 0.58), control2: pt(0.24, 0.42))
                bowl.closeSubpath()
                ctx.fill(bowl, with: .color(soft))
                ctx.stroke(bowl, with: .color(primary), style: stroke)

                // Filled lower half of bowl
                var wine = Path()
                wine.move(to: pt(0.31, 0.34))
                wine.addLine(to: pt(0.69, 0.34))
                wine.addCurve(to: pt(0.50, 0.57), control1: pt(0.70, 0.48), control2: pt(0.61, 0.57))
                wine.addCurve(to: pt(0.31, 0.34), control1: pt(0.39, 0.57), control2: pt(0.30, 0.48))
                wine.closeSubpath()
                ctx.fill(wine, with: .color(primary))

                var stem = Path()
                stem.move(to: pt(0.50, 0.58))
                stem.addLine(to: pt(0.50, 0.88))
                stem.move(to: pt(0.32, 0.88))
                stem.addLine(to: pt(0.68, 0.88))
                ctx.stroke(stem, with: .color(primary), style: StrokeStyle(lineWidth: line * 1.35, lineCap: .round))

            case "liquor_bottle":
                // Broad-shouldered spirits bottle with cork & diamond label
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.42, y: h * 0.06, width: w * 0.16, height: h * 0.10), cornerRadius: 2), with: .color(primary.opacity(0.7)))
                var b = Path()
                b.move(to: pt(0.43, 0.16))
                b.addLine(to: pt(0.57, 0.16))
                b.addLine(to: pt(0.57, 0.30))
                b.addLine(to: pt(0.76, 0.38))
                b.addLine(to: pt(0.76, 0.88))
                b.addQuadCurve(to: pt(0.68, 0.93), control: pt(0.76, 0.93))
                b.addLine(to: pt(0.32, 0.93))
                b.addQuadCurve(to: pt(0.24, 0.88), control: pt(0.24, 0.93))
                b.addLine(to: pt(0.24, 0.38))
                b.addLine(to: pt(0.43, 0.30))
                b.closeSubpath()
                ctx.fill(b, with: .color(primary))
                var diamond = Path()
                diamond.move(to: pt(0.50, 0.50))
                diamond.addLine(to: pt(0.64, 0.64))
                diamond.addLine(to: pt(0.50, 0.78))
                diamond.addLine(to: pt(0.36, 0.64))
                diamond.closeSubpath()
                ctx.fill(diamond, with: .color(detail))

            case "milk_pitcher":
                // Pouring pitcher/jug with spout and loop handle
                var jug = Path()
                jug.move(to: pt(0.18, 0.24))
                jug.addLine(to: pt(0.64, 0.24))
                jug.addCurve(to: pt(0.70, 0.86), control1: pt(0.70, 0.48), control2: pt(0.76, 0.70))
                jug.addQuadCurve(to: pt(0.60, 0.92), control: pt(0.68, 0.92))
                jug.addLine(to: pt(0.30, 0.92))
                jug.addQuadCurve(to: pt(0.22, 0.86), control: pt(0.22, 0.92))
                jug.addCurve(to: pt(0.26, 0.38), control1: pt(0.18, 0.68), control2: pt(0.24, 0.50))
                jug.closeSubpath()
                ctx.fill(jug, with: .color(primary))
                var handle = Path()
                handle.move(to: pt(0.64, 0.32))
                handle.addCurve(to: pt(0.69, 0.68), control1: pt(0.90, 0.34), control2: pt(0.88, 0.66))
                ctx.stroke(handle, with: .color(primary), style: StrokeStyle(lineWidth: line * 1.3, lineCap: .round))

            case "kombucha_bottle", "kombucha":
                // Stubby apothecary kombucha bottle with botanical leaf emblem
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.40, y: h * 0.08, width: w * 0.20, height: h * 0.08), cornerRadius: 2), with: .color(primary.opacity(0.75)))
                var kb = Path()
                kb.move(to: pt(0.41, 0.16))
                kb.addLine(to: pt(0.59, 0.16))
                kb.addLine(to: pt(0.59, 0.28))
                kb.addCurve(to: pt(0.76, 0.48), control1: pt(0.68, 0.32), control2: pt(0.76, 0.38))
                kb.addLine(to: pt(0.76, 0.84))
                kb.addQuadCurve(to: pt(0.66, 0.92), control: pt(0.76, 0.92))
                kb.addLine(to: pt(0.34, 0.92))
                kb.addQuadCurve(to: pt(0.24, 0.84), control: pt(0.24, 0.92))
                kb.addLine(to: pt(0.24, 0.48))
                kb.addCurve(to: pt(0.41, 0.28), control1: pt(0.24, 0.38), control2: pt(0.32, 0.32))
                kb.closeSubpath()
                ctx.fill(kb, with: .color(primary))
                // Leaf inside bottle
                var leaf = Path()
                leaf.move(to: pt(0.50, 0.46))
                leaf.addQuadCurve(to: pt(0.50, 0.78), control: pt(0.66, 0.60))
                leaf.addQuadCurve(to: pt(0.50, 0.46), control: pt(0.34, 0.60))
                ctx.fill(leaf, with: .color(detail))

            case "herbal_mug", "leaf":
                // Botanical herbal tea mug with sprouting leaf pair
                var leafL = Path()
                leafL.move(to: pt(0.48, 0.38))
                leafL.addQuadCurve(to: pt(0.28, 0.14), control: pt(0.28, 0.30))
                leafL.addQuadCurve(to: pt(0.48, 0.38), control: pt(0.48, 0.18))
                ctx.fill(leafL, with: .color(primary.opacity(0.72)))

                var leafR = Path()
                leafR.move(to: pt(0.48, 0.38))
                leafR.addQuadCurve(to: pt(0.70, 0.16), control: pt(0.50, 0.18))
                leafR.addQuadCurve(to: pt(0.48, 0.38), control: pt(0.70, 0.32))
                ctx.fill(leafR, with: .color(primary))

                let cupRect = CGRect(x: w * 0.20, y: h * 0.42, width: w * 0.50, height: h * 0.46)
                ctx.fill(Path(roundedRect: cupRect, cornerRadius: w * 0.12), with: .color(primary))
                var handle = Path()
                handle.move(to: pt(0.70, 0.50))
                handle.addCurve(to: pt(0.70, 0.74), control1: pt(0.88, 0.50), control2: pt(0.88, 0.74))
                ctx.stroke(handle, with: .color(primary), style: StrokeStyle(lineWidth: line * 1.3, lineCap: .round))

            case "lemonade_glass":
                // Tall glass with lemon slice on rim & straw
                ctx.fill(Path(ellipseIn: CGRect(x: w * 0.56, y: h * 0.16, width: w * 0.30, height: h * 0.30)), with: .color(primary.opacity(0.55)))
                var straw = Path()
                straw.move(to: pt(0.44, 0.34))
                straw.addLine(to: pt(0.32, 0.10))
                ctx.stroke(straw, with: .color(primary), style: StrokeStyle(lineWidth: line * 1.3, lineCap: .round))
                var glass = Path()
                glass.move(to: pt(0.24, 0.30))
                glass.addLine(to: pt(0.72, 0.30))
                glass.addLine(to: pt(0.64, 0.90))
                glass.addLine(to: pt(0.32, 0.90))
                glass.closeSubpath()
                ctx.fill(glass, with: .color(primary))
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.36, y: h * 0.52, width: w * 0.14, height: h * 0.14), cornerRadius: 3), with: .color(detail))

            case "plant_carton":
                var top = Path()
                top.move(to: pt(0.32, 0.12))
                top.addLine(to: pt(0.68, 0.12))
                top.addLine(to: pt(0.76, 0.30))
                top.addLine(to: pt(0.24, 0.30))
                top.closeSubpath()
                ctx.fill(top, with: .color(primary.opacity(0.7)))
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.24, y: h * 0.30, width: w * 0.52, height: h * 0.62), cornerRadius: 4), with: .color(primary))
                var leaf = Path()
                leaf.move(to: pt(0.50, 0.46))
                leaf.addQuadCurve(to: pt(0.50, 0.74), control: pt(0.66, 0.58))
                leaf.addQuadCurve(to: pt(0.50, 0.46), control: pt(0.34, 0.58))
                ctx.fill(leaf, with: .color(detail))

            case "espresso_cup":
                // Petite demitasse cup + saucer
                var cup = Path()
                cup.move(to: pt(0.22, 0.42))
                cup.addLine(to: pt(0.68, 0.42))
                cup.addLine(to: pt(0.62, 0.76))
                cup.addLine(to: pt(0.28, 0.76))
                cup.closeSubpath()
                ctx.fill(cup, with: .color(primary))
                var hdl = Path()
                hdl.move(to: pt(0.67, 0.48))
                hdl.addCurve(to: pt(0.65, 0.66), control1: pt(0.84, 0.48), control2: pt(0.84, 0.66))
                ctx.stroke(hdl, with: .color(primary), style: StrokeStyle(lineWidth: line * 1.2, lineCap: .round))
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.18, y: h * 0.78, width: w * 0.58, height: h * 0.08), cornerRadius: 3), with: .color(primary.opacity(0.75)))

            case "tall_latte":
                var glass = Path()
                glass.move(to: pt(0.26, 0.22))
                glass.addLine(to: pt(0.74, 0.22))
                glass.addLine(to: pt(0.64, 0.90))
                glass.addLine(to: pt(0.36, 0.90))
                glass.closeSubpath()
                ctx.fill(glass, with: .color(primary))
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.28, y: h * 0.34, width: w * 0.44, height: h * 0.10), cornerRadius: 2), with: .color(detail))
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.32, y: h * 0.56, width: w * 0.36, height: h * 0.09), cornerRadius: 2), with: .color(detail.opacity(0.75)))

            case "iced_glass":
                var straw = Path()
                straw.move(to: pt(0.48, 0.36))
                straw.addLine(to: pt(0.68, 0.10))
                ctx.stroke(straw, with: .color(primary), style: StrokeStyle(lineWidth: line * 1.35, lineCap: .round))
                var g = Path()
                g.move(to: pt(0.24, 0.28))
                g.addLine(to: pt(0.76, 0.28))
                g.addLine(to: pt(0.68, 0.90))
                g.addLine(to: pt(0.32, 0.90))
                g.closeSubpath()
                ctx.fill(g, with: .color(primary))
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.34, y: h * 0.42, width: w * 0.14, height: h * 0.14), cornerRadius: 2), with: .color(detail))
                ctx.fill(Path(roundedRect: CGRect(x: w * 0.52, y: h * 0.56, width: w * 0.14, height: h * 0.14), cornerRadius: 2), with: .color(detail))

            case "cocktail_glass", "cocktail":
                var tri = Path()
                tri.move(to: pt(0.18, 0.24))
                tri.addLine(to: pt(0.82, 0.24))
                tri.addLine(to: pt(0.50, 0.58))
                tri.closeSubpath()
                ctx.fill(tri, with: .color(primary))
                var stem = Path()
                stem.move(to: pt(0.50, 0.58))
                stem.addLine(to: pt(0.50, 0.88))
                stem.move(to: pt(0.32, 0.88))
                stem.addLine(to: pt(0.68, 0.88))
                ctx.stroke(stem, with: .color(primary), style: StrokeStyle(lineWidth: line * 1.3, lineCap: .round))
                var pick = Path()
                pick.move(to: pt(0.52, 0.34))
                pick.addLine(to: pt(0.74, 0.12))
                ctx.stroke(pick, with: .color(primary.opacity(0.78)), style: stroke)
                ctx.fill(Path(ellipseIn: CGRect(x: w * 0.55, y: h * 0.22, width: w * 0.13, height: h * 0.13)), with: .color(detail))

            default:
                // Clean tapered everyday glass tumbler with wave meniscus
                var glass = Path()
                glass.move(to: pt(0.20, 0.16))
                glass.addLine(to: pt(0.80, 0.16))
                glass.addLine(to: pt(0.70, 0.88))
                glass.addQuadCurve(to: pt(0.62, 0.92), control: pt(0.69, 0.92))
                glass.addLine(to: pt(0.38, 0.92))
                glass.addQuadCurve(to: pt(0.30, 0.88), control: pt(0.31, 0.92))
                glass.closeSubpath()
                ctx.fill(glass, with: .color(soft))
                ctx.stroke(glass, with: .color(primary), style: stroke)

                var water = Path()
                water.move(to: pt(0.25, 0.42))
                water.addCurve(to: pt(0.75, 0.42), control1: pt(0.40, 0.34), control2: pt(0.60, 0.50))
                water.addLine(to: pt(0.68, 0.88))
                water.addLine(to: pt(0.32, 0.88))
                water.closeSubpath()
                ctx.fill(water, with: .color(primary))
            }
        }
        .frame(width: size, height: size)
    }

    private func drawCoffeeBean(
        ctx: inout GraphicsContext,
        center: CGPoint,
        rx: CGFloat,
        ry: CGFloat,
        angle: CGFloat,
        fill: Color,
        crease: Color,
        lineWidth: CGFloat
    ) {
        var copy = ctx
        copy.translateBy(x: center.x, y: center.y)
        copy.rotate(by: .radians(angle))
        let rect = CGRect(x: -rx, y: -ry, width: rx * 2, height: ry * 2)
        copy.fill(Path(ellipseIn: rect), with: .color(fill))

        var seam = Path()
        seam.move(to: CGPoint(x: 0, y: -ry * 0.85))
        seam.addCurve(
            to: CGPoint(x: 0, y: ry * 0.85),
            control1: CGPoint(x: rx * 0.42, y: -ry * 0.25),
            control2: CGPoint(x: -rx * 0.42, y: ry * 0.25)
        )
        copy.stroke(seam, with: .color(crease), style: StrokeStyle(lineWidth: lineWidth * 0.95, lineCap: .round))
    }
}

/// Soulful rounded-square badge wrapping `OriginalDrinkIcon` for lists, logs, and settings cards.
public struct DrinkIconBadge: View {
    public let iconKey: String
    public let color: Color
    public var size: CGFloat = 34
    public var iconSize: CGFloat = 20

    public init(iconKey: String, color: Color, size: CGFloat = 34, iconSize: CGFloat = 20) {
        self.iconKey = iconKey
        self.color = color
        self.size = size
        self.iconSize = iconSize
    }

    public var body: some View {
        ZStack {
            RoundedRectangle(cornerRadius: size * 0.28, style: .continuous)
                .fill(color.opacity(0.14))
                .frame(width: size, height: size)

            OriginalDrinkIcon(iconKey: iconKey, color: color, size: iconSize)
        }
    }
}
