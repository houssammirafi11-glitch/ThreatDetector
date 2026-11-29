package com.insider.analytics;

import com.insider.logging.AlertLogger;
import com.insider.model.UserActivity;

public class DeviationAnalyzer {
    private static final double HIGH_Z_THRESHOLD = 2.5;
    private static final double MEDIUM_Z_THRESHOLD = 2.0;

    public boolean analyze(UserActivity activity, BaselineProfile baseline, AlertLogger logger) {
        if (activity == null || logger == null) {
            return false;
        }

        String empId = activity.getEmployeeId();
        String action = activity.getActionType() != null ? activity.getActionType().trim() : "UNKNOWN";
        int hour = activity.getTimestamp().getHour();
        double volume = activity.getDataVolumeMb();

        if (baseline == null || baseline.getSampleSize() == 0) {
            logger.logAlert("MEDIUM", empId,
                "Aucune baseline disponible pour l'employé. Activité non vérifiée : " + action + " à " + hour + "h");
            return true;
        }

        double volumeZScore = (volume - baseline.getMeanVolume()) / baseline.getStdDevVolume();
        double hourZScore = Math.abs(hour - baseline.getMeanHour()) / baseline.getStdDevHour();

        boolean isSensitiveFolder = "SENSITIVE_FOLDER_ACCESS".equalsIgnoreCase(action);
        boolean isOffHours = (hour < 6 || hour >= 22);

        if (volumeZScore > HIGH_Z_THRESHOLD && (isSensitiveFolder || isOffHours)) {
            logger.logAlert("CRITICAL", empId, String.format(
                "Exfiltration potentielle : %.2f Mo (Z=%.2f) lors de %s à %02dh",
                volume, volumeZScore, action, hour
            ));
            return true;
        }

        if (volumeZScore > HIGH_Z_THRESHOLD) {
            logger.logAlert("HIGH", empId, String.format(
                "Pic critique de volume : %.2f Mo contre moyenne %.2f Mo (Z=%.2f)",
                volume, baseline.getMeanVolume(), volumeZScore
            ));
            return true;
        }

        if (volumeZScore > MEDIUM_Z_THRESHOLD || (isOffHours && hourZScore > MEDIUM_Z_THRESHOLD)) {
            logger.logAlert("MEDIUM", empId, String.format(
                "Écart comportemental sur %s à %02dh (volZ=%.2f, hourZ=%.2f)",
                action, hour, volumeZScore, hourZScore
            ));
            return true;
        }

        if (isSensitiveFolder) {
            logger.logAlert("LOW", empId, String.format(
                "Accès à un dossier sensible à %02dh (volume %.2f Mo)",
                hour, volume
            ));
            return true;
        }

        return false;
    }
}