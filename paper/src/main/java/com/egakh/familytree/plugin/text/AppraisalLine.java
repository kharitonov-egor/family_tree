package com.egakh.familytree.plugin.text;

import com.egakh.familytree.appraisal.MountAppraisal;

import java.util.Locale;

/** The plugin's version of the mod's {@code AppraisalText}, with the same keys, markers, and colors. */
public final class AppraisalLine {
    private AppraisalLine() {}

    public static Text line(String language, MountAppraisal appraisal) {
        Text line = Text.empty();
        boolean first = true;
        for (MountAppraisal.Row row : appraisal.rows()) {
            if (!first) line.append(Text.literal(" · ").color(Text.Color.GRAY));
            first = false;
            line.append(Messages.tr(language, "familytree.appraisal." + row.stat().name().toLowerCase(Locale.ROOT), row.shownValue()));
            String marker = MountAppraisal.marker(row.trend());
            if (!marker.isEmpty()) line.append(Text.literal(" " + marker).rgb(MountAppraisal.markerColor(row.trend())));
            Integer percent = row.percentOfRange();
            if (percent != null)
                line.append(Text.literal(" ").append(Messages.tr(language, "familytree.appraisal.range", String.valueOf(percent)))
                        .rgb(MountAppraisal.rangeColor(percent)));
        }
        if (appraisal.fixedStats())
            line.append(Text.literal(" ").append(Messages.tr(language, "familytree.appraisal.fixed")).rgb(MountAppraisal.NOTE_COLOR));
        return line;
    }
}
