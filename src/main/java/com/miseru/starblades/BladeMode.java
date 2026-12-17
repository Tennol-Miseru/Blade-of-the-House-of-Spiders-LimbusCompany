package com.miseru.starblades;

import net.minecraft.text.Text;

public enum BladeMode {
    BASE("base", "断缘：未继承"),
    UNPREDICTABLE("unpredictable", "断缘：不可预测的变化无常"),
    CHEATING("cheating", "断缘：犯规"),
    ACCELERATE("accelerate", "断缘：狩猎"),
    REUNION("reunion", "断缘：再会");

    private final String id;
    private final String displayName;

    BladeMode(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String id() {
        return id;
    }

    public Text text() {
        return Text.literal(displayName);
    }

    public static BladeMode fromId(String id) {
        for (BladeMode mode : values()) {
            if (mode.id.equalsIgnoreCase(id)) return mode;
        }
        return BASE;
    }
}
