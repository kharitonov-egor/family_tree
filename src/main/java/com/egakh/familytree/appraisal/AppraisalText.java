package com.egakh.familytree.appraisal;

import com.egakh.familytree.util.HorseStatUnits.Stat;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.Locale;

/** One action bar line: each stat, ▲ or ▼ against both parents, and where it sits in the species range. */
public final class AppraisalText {
    private AppraisalText() {}

    public static MutableComponent line(MountAppraisal appraisal) {
        MutableComponent line = Component.empty();
        boolean first = true;
        for (MountAppraisal.Row row : appraisal.rows()) {
            if (!first) line.append(Component.literal(" · ").withStyle(ChatFormatting.GRAY));
            first = false;
            line.append(Component.translatable("familytree.appraisal." + key(row.stat()), row.shownValue()));
            String marker = MountAppraisal.marker(row.trend());
            if (!marker.isEmpty()) {
                int color = MountAppraisal.markerColor(row.trend()) & 0xFFFFFF;
                line.append(Component.literal(" " + marker).withStyle(style -> style.withColor(color)));
            }
            Integer percent = row.percentOfRange();
            if (percent != null) {
                int color = MountAppraisal.rangeColor(percent) & 0xFFFFFF;
                line.append(Component.literal(" ").append(Component.translatable("familytree.appraisal.range", String.valueOf(percent)))
                        .withStyle(style -> style.withColor(color)));
            }
        }
        if (appraisal.fixedStats())
            line.append(Component.literal(" ").append(Component.translatable("familytree.appraisal.fixed"))
                    .withStyle(style -> style.withColor(MountAppraisal.NOTE_COLOR & 0xFFFFFF)));
        return line;
    }

    public static String key(Stat stat) {
        return stat.name().toLowerCase(Locale.ROOT);
    }
}
