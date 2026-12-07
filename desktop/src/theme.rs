use egui::Color32;

use crate::models::{ThemeId, ThemePalette};

pub const fn rgb(r: u8, g: u8, b: u8) -> Color32 {
    Color32::from_rgb(r, g, b)
}

impl ThemeId {
    pub const ALL: [ThemeId; 8] = [
        ThemeId::TwinWarm,
        ThemeId::SkyBlue,
        ThemeId::SakuraPink,
        ThemeId::MintGreen,
        ThemeId::Lavender,
        ThemeId::Slate,
        ThemeId::EditorialPaper,
        ThemeId::InkNight,
    ];

    pub fn all() -> &'static [ThemeId] {
        &Self::ALL
    }

    pub fn label(self) -> &'static str {
        match self {
            ThemeId::TwinWarm => "松绿暖纸",
            ThemeId::SkyBlue => "晴空蓝",
            ThemeId::SakuraPink => "樱花粉",
            ThemeId::MintGreen => "薄荷绿",
            ThemeId::Lavender => "薰衣紫",
            ThemeId::Slate => "静谧灰",
            ThemeId::EditorialPaper => "素纸书墨",
            ThemeId::InkNight => "深夜墨韵",
        }
    }

    pub fn mood_badge(self) -> &'static str {
        match self {
            ThemeId::TwinWarm => "松绿暖纸",
            ThemeId::SkyBlue => "晴空蓝",
            ThemeId::SakuraPink => "樱花粉",
            ThemeId::MintGreen => "薄荷绿",
            ThemeId::Lavender => "薰衣紫",
            ThemeId::Slate => "静谧灰",
            ThemeId::EditorialPaper => "素纸书墨 · 书卷",
            ThemeId::InkNight => "深夜墨韵 · 护眼暗色",
        }
    }

    pub fn palette(self) -> ThemePalette {
        palette_for(self)
    }
}

pub fn palette_for(id: ThemeId) -> ThemePalette {
    match id {
        ThemeId::TwinWarm => ThemePalette {
            id: ThemeId::TwinWarm,
            name: "松绿暖纸",
            canvas_bg: rgb(0xFA, 0xF7, 0xF2),           // #FAF7F2
            header_gradient_top: rgb(0xF4, 0xEF, 0xE6), // #F4EFE6
            card_bg: rgb(0xFF, 0xFF, 0xFF),             // #FFFFFF
            accent: rgb(0x2F, 0x6F, 0x5E),              // #2F6F5E
            button_bg: rgb(0x2F, 0x6F, 0x5E),           // #2F6F5E
            button_pressed_bg: rgb(0x24, 0x57, 0x4A),   // #24574A
            button_text: rgb(0xFF, 0xFF, 0xFF),         // #FFFFFF
            coral: rgb(0xD9, 0x6B, 0x52),               // #D96B52
            amber: rgb(0xC9, 0x8A, 0x2C),               // #C98A2C
            text_primary: rgb(0x1E, 0x29, 0x26),        // #1E2926
            text_secondary: rgb(0x66, 0x73, 0x6E),      // #66736E
            border: rgb(0xEA, 0xE3, 0xD8),              // #EAE3D8
            break_bg: rgb(0xFD, 0xF3, 0xE1),            // #FDF3E1
            break_accent: rgb(0xC9, 0x8A, 0x2C),        // #C98A2C
            danger: rgb(0xD9, 0x6B, 0x52),              // #D96B52
            success: rgb(0x2F, 0x6F, 0x5E),             // #2F6F5E
            pill_bg: rgb(0xEF, 0xE9, 0xDF),             // #EFE9DF
        },
        ThemeId::SkyBlue => ThemePalette {
            id: ThemeId::SkyBlue,
            name: "晴空蓝",
            canvas_bg: rgb(0xF4, 0xFB, 0xFE),
            header_gradient_top: rgb(0xEB, 0xF8, 0xFC), // #EBF8FC
            card_bg: rgb(0xFF, 0xFF, 0xFF),             // #FFFFFF
            accent: rgb(0x7D, 0xD5, 0xF0),              // #7DD5F0
            button_bg: rgb(0x0E, 0x74, 0x90),           // #0E7490
            button_pressed_bg: rgb(0x0B, 0x5D, 0x73),
            button_text: rgb(0xFF, 0xFF, 0xFF),
            coral: rgb(0xD9, 0x6B, 0x52),
            amber: rgb(0xC9, 0x8A, 0x2C),
            text_primary: rgb(0x3A, 0x36, 0x50),        // #3A3650
            text_secondary: rgb(0x64, 0x68, 0x7A),
            border: rgb(0xD8, 0xED, 0xF4),
            break_bg: rgb(0xFD, 0xF3, 0xE1),
            break_accent: rgb(0xC9, 0x8A, 0x2C),
            danger: rgb(0xC8, 0x4B, 0x55),
            success: rgb(0x0E, 0x74, 0x90),
            pill_bg: rgb(0xE2, 0xF4, 0xFA),
        },
        ThemeId::SakuraPink => ThemePalette {
            id: ThemeId::SakuraPink,
            name: "樱花粉",
            canvas_bg: rgb(0xFF, 0xF9, 0xFA),
            header_gradient_top: rgb(0xFF, 0xF3, 0xF4), // #FFF3F4
            card_bg: rgb(0xFF, 0xFF, 0xFF),             // #FFFFFF
            accent: rgb(0xFA, 0xB0, 0xB5),              // #FAB0B5
            button_bg: rgb(0xC2, 0x41, 0x5A),           // #C2415A
            button_pressed_bg: rgb(0xA3, 0x33, 0x49),
            button_text: rgb(0xFF, 0xFF, 0xFF),
            coral: rgb(0xD9, 0x6B, 0x52),
            amber: rgb(0xC9, 0x8A, 0x2C),
            text_primary: rgb(0x3A, 0x2E, 0x33),        // #3A2E33
            text_secondary: rgb(0x72, 0x61, 0x68),
            border: rgb(0xF4, 0xDC, 0xE0),
            break_bg: rgb(0xFD, 0xF3, 0xE1),
            break_accent: rgb(0xC9, 0x8A, 0x2C),
            danger: rgb(0xC2, 0x41, 0x5A),
            success: rgb(0x2F, 0x7A, 0x63),
            pill_bg: rgb(0xFC, 0xE8, 0xEB),
        },
        ThemeId::MintGreen => ThemePalette {
            id: ThemeId::MintGreen,
            name: "薄荷绿",
            canvas_bg: rgb(0xF5, 0xFC, 0xF8),
            header_gradient_top: rgb(0xED, 0xF9, 0xF3), // #EDF9F3
            card_bg: rgb(0xFF, 0xFF, 0xFF),             // #FFFFFF
            accent: rgb(0x68, 0xCB, 0x9D),              // #68CB9D
            button_bg: rgb(0x1F, 0x7A, 0x53),           // #1F7A53
            button_pressed_bg: rgb(0x18, 0x62, 0x42),
            button_text: rgb(0xFF, 0xFF, 0xFF),
            coral: rgb(0xD9, 0x6B, 0x52),
            amber: rgb(0xC9, 0x8A, 0x2C),
            text_primary: rgb(0x1F, 0x33, 0x2A),        // #1F332A
            text_secondary: rgb(0x56, 0x6B, 0x61),
            border: rgb(0xD6, 0xED, 0xE1),
            break_bg: rgb(0xFD, 0xF3, 0xE1),
            break_accent: rgb(0xC9, 0x8A, 0x2C),
            danger: rgb(0xC8, 0x50, 0x4B),
            success: rgb(0x1F, 0x7A, 0x53),
            pill_bg: rgb(0xE1, 0xF4, 0xEA),
        },
        ThemeId::Lavender => ThemePalette {
            id: ThemeId::Lavender,
            name: "薰衣紫",
            canvas_bg: rgb(0xF7, 0xF8, 0xFD),
            header_gradient_top: rgb(0xF1, 0xF3, 0xFB), // #F1F3FB
            card_bg: rgb(0xFF, 0xFF, 0xFF),             // #FFFFFF
            accent: rgb(0x9B, 0xA9, 0xDD),              // #9BA9DD
            button_bg: rgb(0x4C, 0x5B, 0x99),           // #4C5B99
            button_pressed_bg: rgb(0x3C, 0x49, 0x7D),
            button_text: rgb(0xFF, 0xFF, 0xFF),
            coral: rgb(0xD9, 0x6B, 0x52),
            amber: rgb(0xC9, 0x8A, 0x2C),
            text_primary: rgb(0x2E, 0x32, 0x48),        // #2E3248
            text_secondary: rgb(0x62, 0x67, 0x7F),
            border: rgb(0xE0, 0xE4, 0xF3),
            break_bg: rgb(0xFD, 0xF3, 0xE1),
            break_accent: rgb(0xC9, 0x8A, 0x2C),
            danger: rgb(0xC6, 0x51, 0x5C),
            success: rgb(0x34, 0x7A, 0x65),
            pill_bg: rgb(0xE8, 0xEC, 0xFA),
        },
        ThemeId::Slate => ThemePalette {
            id: ThemeId::Slate,
            name: "静谧灰",
            canvas_bg: rgb(0xF8, 0xF9, 0xFA),
            header_gradient_top: rgb(0xF3, 0xF4, 0xF6), // #F3F4F6
            card_bg: rgb(0xFF, 0xFF, 0xFF),             // #FFFFFF
            accent: rgb(0xBB, 0xBB, 0xBB),              // #BBBBBB
            button_bg: rgb(0x52, 0x58, 0x66),           // #525866
            button_pressed_bg: rgb(0x3F, 0x44, 0x50),
            button_text: rgb(0xFF, 0xFF, 0xFF),
            coral: rgb(0xD9, 0x6B, 0x52),
            amber: rgb(0xC9, 0x8A, 0x2C),
            text_primary: rgb(0x26, 0x29, 0x2E),        // #26292E
            text_secondary: rgb(0x5E, 0x64, 0x70),
            border: rgb(0xE2, 0xE5, 0xE9),
            break_bg: rgb(0xFD, 0xF3, 0xE1),
            break_accent: rgb(0xC9, 0x8A, 0x2C),
            danger: rgb(0xC4, 0x4D, 0x4D),
            success: rgb(0x2F, 0x6F, 0x5E),
            pill_bg: rgb(0xEB, 0xED, 0xF0),
        },
        ThemeId::EditorialPaper => ThemePalette {
            id: ThemeId::EditorialPaper,
            name: "素纸书墨",
            canvas_bg: rgb(0xF4, 0xEF, 0xE6),           // #F4EFE6 archival cotton paper
            header_gradient_top: rgb(0xEC, 0xE5, 0xD8), // #ECE5D8 letterpress top wash
            card_bg: rgb(0xFB, 0xF9, 0xF4),             // #FBF9F4 gallery warm ivory
            accent: rgb(0x32, 0x4B, 0x5C),              // #324B5C indigo-ink swatch
            button_bg: rgb(0x2D, 0x48, 0x59),           // #2D4859 deep indigo sumi-ink
            button_pressed_bg: rgb(0x21, 0x36, 0x43),
            button_text: rgb(0xFB, 0xF9, 0xF4),         // #FBF9F4 warm ivory
            coral: rgb(0xB8, 0x4A, 0x39),               // #B84A39 vermilion seal red
            amber: rgb(0xAE, 0x76, 0x22),               // #AE7622 antique ochre
            text_primary: rgb(0x1F, 0x1D, 0x1A),        // #1F1D1A sumi ink black
            text_secondary: rgb(0x66, 0x60, 0x57),      // #666057 warm stone taupe
            border: rgb(0xDD, 0xD4, 0xC4),              // #DDD4C4 paper-edge hairline
            break_bg: rgb(0xF5, 0xEB, 0xD7),            // #F5EBD7 warm parchment break
            break_accent: rgb(0xA6, 0x6D, 0x1B),        // #A66D1B gilded ochre
            danger: rgb(0xB8, 0x4A, 0x39),
            success: rgb(0x2D, 0x48, 0x59),
            pill_bg: rgb(0xE9, 0xE2, 0xD4),             // #E9E2D4 soft linen pill
        },
        ThemeId::InkNight => ThemePalette {
            id: ThemeId::InkNight,
            name: "深夜墨韵",
            canvas_bg: rgb(0x14, 0x18, 0x17),           // #141817 deep forest-obsidian
            header_gradient_top: rgb(0x1C, 0x23, 0x20), // #1C2320 nocturnal mist wash
            card_bg: rgb(0x1C, 0x21, 0x1F),             // #1C211F matte slate-ink card
            accent: rgb(0x23, 0x30, 0x2C),              // #23302C dark obsidian-pine swatch
            button_bg: rgb(0x2B, 0x70, 0x5C),           // #2B705C deep luminous pine
            button_pressed_bg: rgb(0x22, 0x5B, 0x4A),
            button_text: rgb(0xF6, 0xF4, 0xEE),         // #F6F4EE warm moonlight off-white
            coral: rgb(0xE5, 0x84, 0x6D),               // #E5846D warm terracotta coral
            amber: rgb(0xE5, 0xAC, 0x4F),               // #E5AC4F desk-lamp amber
            text_primary: rgb(0xEC, 0xE8, 0xDF),        // #ECE8DF warm parchment ink
            text_secondary: rgb(0x97, 0xA3, 0x9E),      // #97A39E calm sage stone
            border: rgb(0x2E, 0x38, 0x34),              // #2E3834 whisper-fine charcoal edge
            break_bg: rgb(0x1E, 0x1A, 0x14),            // #1E1A14 cozy candlelit sepia break
            break_accent: rgb(0xE0, 0xA4, 0x46),        // #E0A446 warm lantern gold
            danger: rgb(0xD9, 0x68, 0x57),
            success: rgb(0x6E, 0xC4, 0xA7),             // #6EC4A7 luminous sage-jade text accent
            pill_bg: rgb(0x25, 0x2C, 0x29),             // #252C29 graphite capsule
        },
    }
}

pub fn color_to_hex(c: Color32) -> String {
    format!("#{:02X}{:02X}{:02X}", c.r(), c.g(), c.b())
}

pub fn relative_luminance(c: Color32) -> f64 {
    fn chan(v: u8) -> f64 {
        let s = f64::from(v) / 255.0;
        if s <= 0.03928 {
            s / 12.92
        } else {
            ((s + 0.055) / 1.055).powf(2.4)
        }
    }
    0.2126 * chan(c.r()) + 0.7152 * chan(c.g()) + 0.0722 * chan(c.b())
}

pub fn contrast_ratio(a: Color32, b: Color32) -> f64 {
    let la = relative_luminance(a);
    let lb = relative_luminance(b);
    let (hi, lo) = if la > lb { (la, lb) } else { (lb, la) };
    (hi + 0.05) / (lo + 0.05)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn twin_warm_exact_spec_hex_values() {
        let p = ThemeId::TwinWarm.palette();
        assert_eq!(color_to_hex(p.canvas_bg), "#FAF7F2");
        assert_eq!(color_to_hex(p.card_bg), "#FFFFFF");
        assert_eq!(color_to_hex(p.accent), "#2F6F5E");
        assert_eq!(color_to_hex(p.button_bg), "#2F6F5E");
        assert_eq!(color_to_hex(p.button_pressed_bg), "#24574A");
        assert_eq!(color_to_hex(p.coral), "#D96B52");
        assert_eq!(color_to_hex(p.amber), "#C98A2C");
        assert_eq!(color_to_hex(p.text_primary), "#1E2926");
        assert_eq!(color_to_hex(p.text_secondary), "#66736E");
        assert_eq!(color_to_hex(p.border), "#EAE3D8");
        assert_eq!(color_to_hex(p.break_bg), "#FDF3E1");
        assert_eq!(color_to_hex(p.break_accent), "#C98A2C");
    }

    #[test]
    fn video_themes_match_spec_hex_values() {
        let sky = ThemeId::SkyBlue.palette();
        assert_eq!(color_to_hex(sky.accent), "#7DD5F0");
        assert_eq!(color_to_hex(sky.button_bg), "#0E7490");
        assert_eq!(color_to_hex(sky.header_gradient_top), "#EBF8FC");
        assert_eq!(color_to_hex(sky.text_primary), "#3A3650");

        let sakura = ThemeId::SakuraPink.palette();
        assert_eq!(color_to_hex(sakura.accent), "#FAB0B5");
        assert_eq!(color_to_hex(sakura.button_bg), "#C2415A");
        assert_eq!(color_to_hex(sakura.header_gradient_top), "#FFF3F4");
        assert_eq!(color_to_hex(sakura.text_primary), "#3A2E33");

        let mint = ThemeId::MintGreen.palette();
        assert_eq!(color_to_hex(mint.accent), "#68CB9D");
        assert_eq!(color_to_hex(mint.button_bg), "#1F7A53");
        assert_eq!(color_to_hex(mint.header_gradient_top), "#EDF9F3");
        assert_eq!(color_to_hex(mint.text_primary), "#1F332A");

        let lav = ThemeId::Lavender.palette();
        assert_eq!(color_to_hex(lav.accent), "#9BA9DD");
        assert_eq!(color_to_hex(lav.button_bg), "#4C5B99");
        assert_eq!(color_to_hex(lav.header_gradient_top), "#F1F3FB");
        assert_eq!(color_to_hex(lav.text_primary), "#2E3248");

        let slate = ThemeId::Slate.palette();
        assert_eq!(color_to_hex(slate.accent), "#BBBBBB");
        assert_eq!(color_to_hex(slate.button_bg), "#525866");
        assert_eq!(color_to_hex(slate.header_gradient_top), "#F3F4F6");
        assert_eq!(color_to_hex(slate.text_primary), "#26292E");
    }

    #[test]
    fn all_themes_exist_and_meet_contrast_requirements() {
        assert_eq!(ThemeId::all().len(), 8);
        assert_eq!(ThemeId::default(), ThemeId::TwinWarm);
        assert!(ThemeId::InkNight.palette().is_dark());
        assert!(!ThemeId::EditorialPaper.palette().is_dark());
        assert!(!ThemeId::TwinWarm.palette().is_dark());
        for &id in ThemeId::all() {
            let p = id.palette();
            assert_eq!(p.id, id);
            assert!(!p.name.is_empty());
            assert!(
                contrast_ratio(p.button_text, p.button_bg) >= 4.5,
                "button contrast too low for {:?}",
                id
            );
            assert!(
                contrast_ratio(p.text_primary, p.card_bg) >= 7.0,
                "primary text contrast too low on card for {:?}",
                id
            );
            assert!(
                contrast_ratio(p.text_primary, p.canvas_bg) >= 7.0,
                "primary text contrast too low on canvas for {:?}",
                id
            );
            assert!(
                contrast_ratio(p.text_secondary, p.card_bg) >= 4.5,
                "secondary text contrast too low on card for {:?}",
                id
            );
            assert!(
                contrast_ratio(p.text_primary, p.break_bg) >= 7.0,
                "primary text contrast too low on break_bg for {:?}",
                id
            );
            assert!(
                contrast_ratio(p.accent_text(), p.card_bg) >= 4.5,
                "accent text contrast too low on card for {:?}",
                id
            );
            if p.is_dark() {
                assert!(
                    contrast_ratio(p.break_button_text(), p.break_accent) >= 4.5,
                    "dark break button contrast too low for {:?}",
                    id
                );
            }
        }
    }
}
