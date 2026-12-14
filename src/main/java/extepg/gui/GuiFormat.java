package extepg.gui;

import extepg.model.TimerModel;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

final class GuiFormat {

    private GuiFormat() {
    }

    static String hhmm(int value) {
        if (value < 0) {
            return null;
        }

        return String.format("%02d:%02d", value / 100, value % 100);
    }

    static LocalDate timerDate(TimerModel timerModel, ZoneId vdrZone) {
        long day = timerModel.getWeekdays() > 0 ? timerModel.getFirstDay() : timerModel.getDay();
        long epoch = day > 0 ? day : timerModel.getStartTime();
        if (epoch <= 0) {
            return null;
        }

        return Instant.ofEpochSecond(epoch).atZone(vdrZone).toLocalDate();
    }

    static String seasonEpisode(Integer season, Integer episode, String missing) {
        if (season == null && episode == null) {
            return "";
        }

        return part("S", season, missing) + part("E", episode, missing);
    }

    private static String part(String prefix, Integer value, String missing) {
        if (value != null) {
            return prefix + String.format("%02d", value);
        }

        return missing == null ? "" : prefix + missing;
    }
}
