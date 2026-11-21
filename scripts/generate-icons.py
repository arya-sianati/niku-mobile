#!/usr/bin/env python3
"""
Generate iOS and Android app icons from approved master icon assets.
Source: assets/branding/app-icon/niku-icon-1024.png
"""

import os
from PIL import Image, ImageDraw

REPO_ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
SOURCE_1024 = os.path.join(REPO_ROOT, "assets/branding/app-icon/niku-icon-1024.png")
ANDROID_RES = os.path.join(REPO_ROOT, "android/app/src/main/res")
IOS_ASSETS = os.path.join(REPO_ROOT, "ios/Assets")

DENSITIES = {
    "mdpi": {"launcher": 48, "foreground": 108},
    "hdpi": {"launcher": 72, "foreground": 162},
    "xhdpi": {"launcher": 96, "foreground": 216},
    "xxhdpi": {"launcher": 144, "foreground": 324},
    "xxxhdpi": {"launcher": 192, "foreground": 432},
}

def make_round_icon(img: Image.Image) -> Image.Image:
    w, h = img.size
    mask = Image.new("L", (w * 4, h * 4), 0)
    draw = ImageDraw.Draw(mask)
    draw.ellipse((0, 0, w * 4 - 1, h * 4 - 1), fill=255)
    mask = mask.resize((w, h), Image.Resampling.LANCZOS)
    
    round_img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    round_img.paste(img.convert("RGBA"), (0, 0), mask)
    return round_img

def generate_android_icons():
    master = Image.open(SOURCE_1024).convert("RGBA")
    
    # 1. Colors for background
    values_dir = os.path.join(ANDROID_RES, "values")
    os.makedirs(values_dir, exist_ok=True)
    with open(os.path.join(values_dir, "ic_launcher_background.xml"), "w") as f:
        f.write('''<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="ic_launcher_background">#01434C</color>
</resources>
''')

    # 2. Adaptive icon XMLs
    anydpi_dir = os.path.join(ANDROID_RES, "mipmap-anydpi-v26")
    os.makedirs(anydpi_dir, exist_ok=True)
    for xml_name in ["ic_launcher.xml", "ic_launcher_round.xml"]:
        with open(os.path.join(anydpi_dir, xml_name), "w") as f:
            f.write('''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>
''')

    # 3. Density-specific mipmaps and drawables
    for density, sizes in DENSITIES.items():
        launcher_size = sizes["launcher"]
        fg_size = sizes["foreground"]
        
        # Mipmap dir for legacy launcher icons
        mipmap_dir = os.path.join(ANDROID_RES, f"mipmap-{density}")
        os.makedirs(mipmap_dir, exist_ok=True)
        
        # Square launcher icon
        square = master.resize((launcher_size, launcher_size), Image.Resampling.LANCZOS)
        square.save(os.path.join(mipmap_dir, "ic_launcher.png"), "PNG")
        
        # Round launcher icon
        round_icon = make_round_icon(square)
        round_icon.save(os.path.join(mipmap_dir, "ic_launcher_round.png"), "PNG")
        
        # Drawable dir for adaptive foreground
        # In Android adaptive icons, the full canvas is 108dp with a 72dp safe zone.
        # Scale the artwork so it cleanly fits inside the safe zone (66% of canvas).
        drawable_dir = os.path.join(ANDROID_RES, f"drawable-{density}")
        os.makedirs(drawable_dir, exist_ok=True)
        
        fg_canvas = Image.new("RGBA", (fg_size, fg_size), (0, 0, 0, 0))
        # Artwork inside 1024x1024 is already nicely proportioned. We scale the 1024 image
        # down to ~72% of fg_size to guarantee 100% visibility inside any mask.
        target_art_size = int(fg_size * 0.72)
        art_scaled = master.resize((target_art_size, target_art_size), Image.Resampling.LANCZOS)
        offset = (fg_size - target_art_size) // 2
        fg_canvas.paste(art_scaled, (offset, offset), art_scaled)
        fg_canvas.save(os.path.join(drawable_dir, "ic_launcher_foreground.png"), "PNG")

    print("Android icons successfully generated across all densities.")

def generate_ios_icons():
    os.makedirs(IOS_ASSETS, exist_ok=True)
    master = Image.open(SOURCE_1024).convert("RGB")
    master.save(os.path.join(IOS_ASSETS, "AppIcon.png"), "PNG")
    print("iOS AppIcon.png successfully generated at 1024x1024.")

if __name__ == "__main__":
    generate_android_icons()
    generate_ios_icons()
