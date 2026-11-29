package com.insider.analytics;

import com.insider.model.UserActivity;
import java.util.Collections;
import java.util.List;

public class BaselineProfile {
    private static final double MIN_STD_DEV = 1e-4;

    private final String employeeId;
    private double meanVolume;
    private double varianceVolume;
    private double stdDevVolume;
    private double meanHour;
    private double varianceHour;
    private double stdDevHour;
    private int sampleSize;

    public BaselineProfile(String employeeId) {
        if (employeeId == null || employeeId.isBlank()) {
            throw new IllegalArgumentException("employeeId cannot be null or blank");
        }
        this.employeeId = employeeId;
    }

    public void calculateBaseline(List<UserActivity> activities) {
        List<UserActivity> safeList = (activities == null) ? Collections.emptyList() : activities;
        List<UserActivity> userActivities = safeList.stream()
                .filter(act -> act != null && employeeId.equalsIgnoreCase(act.getEmployeeId()))
                .toList();

        this.sampleSize = userActivities.size();
        if (this.sampleSize == 0) {
            this.meanVolume = 0.0;
            this.varianceVolume = 0.0;
            this.stdDevVolume = MIN_STD_DEV;
            this.meanHour = 0.0;
            this.varianceHour = 0.0;
            this.stdDevHour = MIN_STD_DEV;
            return;
        }

        double sumVolume = 0.0;
        double sumHour = 0.0;
        for (UserActivity act : userActivities) {
            sumVolume += act.getDataVolumeMb();
            sumHour += act.getTimestamp().getHour();
        }

        this.meanVolume = sumVolume / this.sampleSize;
        this.meanHour = sumHour / this.sampleSize;

        double sumSqDiffVolume = 0.0;
        double sumSqDiffHour = 0.0;
        for (UserActivity act : userActivities) {
            double diffVol = act.getDataVolumeMb() - this.meanVolume;
            double diffHour = act.getTimestamp().getHour() - this.meanHour;
            sumSqDiffVolume += diffVol * diffVol;
            sumSqDiffHour += diffHour * diffHour;
        }

        this.varianceVolume = sumSqDiffVolume / this.sampleSize;
        this.varianceHour = sumSqDiffHour / this.sampleSize;

        double rawStdVol = Math.sqrt(this.varianceVolume);
        double rawStdHour = Math.sqrt(this.varianceHour);

        this.stdDevVolume = (rawStdVol <= MIN_STD_DEV) ? MIN_STD_DEV : rawStdVol;
        this.stdDevHour = (rawStdHour <= MIN_STD_DEV) ? MIN_STD_DEV : rawStdHour;
    }

    public String getEmployeeId() {
        return employeeId;
    }

    public double getMeanVolume() {
        return meanVolume;
    }

    public double getVarianceVolume() {
        return varianceVolume;
    }

    public double getStdDevVolume() {
        return stdDevVolume;
    }

    public double getMeanHour() {
        return meanHour;
    }

    public double getVarianceHour() {
        return varianceHour;
    }

    public double getStdDevHour() {
        return stdDevHour;
    }

    public int getSampleSize() {
        return sampleSize;
    }

    @Override
    public String toString() {
        return String.format(
            "BaselineProfile[user=%s, n=%d, volMean=%.2fMB, volVar=%.2f, volStd=%.2f, hourMean=%.2fh, hourVar=%.2f, hourStd=%.2f]",
            employeeId, sampleSize, meanVolume, varianceVolume, stdDevVolume, meanHour, varianceHour, stdDevHour
        );
    }
}