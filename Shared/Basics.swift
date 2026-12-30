import SwiftUI

// What the app and its widget both draw with: the logo's colours, the one face, and numbers as Arabic writes and counts them.
// This folder is compiled into both, so nothing here may name anything of the app's own.

/// The logo's colours and nothing else.
enum Brand {
    static let blue = Color(hex: 0x0150A7), blueStrong = Color(hex: 0x003E85), blueDeep = Color(hex: 0x062F66), navy = Color(hex: 0x0B2148), blueMid = Color(hex: 0x2F78D0)
    static let blue50 = Color(hex: 0xF1F6FD), blue100 = Color(hex: 0xE1ECFA), blue200 = Color(hex: 0xBFD4F2), blue300 = Color(hex: 0x8FB3E3)
    static let green = Color(hex: 0x93C55B), greenStrong = Color(hex: 0x4F9628), greenDeep = Color(hex: 0x3E7A1F), greenMid = Color(hex: 0x6FAE3F), greenLeaf = Color(hex: 0x79B547), green100 = Color(hex: 0xE4F1D4), green200 = Color(hex: 0xC6E2A4)
    static let ink = Color(hex: 0x2B3A55), muted = Color(hex: 0x56657C), line = Color(hex: 0xDDE5F0), paper = Color(hex: 0xF8FBFF)
    static let night = Color(hex: 0x06152F), nightPaper = Color(hex: 0x091A38), nightSurface = Color(hex: 0x0B1F40), nightTint = Color(hex: 0x112B52), nightRaised = Color(hex: 0x17335D), nightLine = Color(hex: 0x1C3760)
}

extension Color { init(hex: UInt32) { self.init(.sRGB, red: Double((hex >> 16) & 255) / 255, green: Double((hex >> 8) & 255) / 255, blue: Double(hex & 255) / 255) } }

extension Font {
    static func plex(_ size: CGFloat, _ weight: Font.Weight = .regular) -> Font {
        let name: String
        switch weight { case .bold: name = "IBMPlexSansArabic-Bold"; case .semibold: name = "IBMPlexSansArabic-SemiBold"; case .medium: name = "IBMPlexSansArabic-Medium"; default: name = "IBMPlexSansArabic-Regular" }
        return .custom(name, size: size)
    }
    static let display = plex(30, .bold), headline2 = plex(23, .bold), title2b = plex(18, .bold), titleM = plex(16, .bold), titleS = plex(14, .semibold), body2 = plex(14), small = plex(13), labelM = plex(13, .semibold), labelS = plex(12, .semibold)
}

func ar(_ n: Int) -> String { String(n).map { c in c.wholeNumberValue.map { String("٠١٢٣٤٥٦٧٨٩"[String.Index(utf16Offset: $0, in: "٠١٢٣٤٥٦٧٨٩")]) } ?? String(c) }.joined() }

/// The word alone, as Arabic counts it: «خطوة، خطوتان، خطوات، خطوة».
func countedWord(_ n: Int, _ one: String, _ two: String, _ few: String, _ many: String) -> String { n == 1 ? one : n == 2 ? two : (3...10).contains(n % 100) ? few : many }
/// The number with its word; one and two are said without a digit.
func counted(_ n: Int, _ one: String, _ two: String, _ few: String, _ many: String) -> String { n == 1 || n == 2 ? countedWord(n, one, two, few, many) : ar(n) + " " + countedWord(n, one, two, few, many) }
