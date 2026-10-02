using System;
using System.Collections.Generic;

namespace IndustrialDigitalTwin.Core
{
    public enum ConveyorStatus { Unknown, Normal, Deviation }

    public sealed class TelemetryReading
    {
        public string EquipmentId { get; }
        public DateTimeOffset Timestamp { get; }
        public double MotorTemperatureC { get; }
        public double LoadPercent { get; }
        public double BeltSpeedMps { get; }

        public TelemetryReading(string equipmentId, DateTimeOffset timestamp,
            double motorTemperatureC, double loadPercent, double beltSpeedMps)
        {
            if (string.IsNullOrWhiteSpace(equipmentId))
                throw new ArgumentException("Equipment ID is required.", nameof(equipmentId));
            RequireFinite(motorTemperatureC, nameof(motorTemperatureC));
            RequireFinite(loadPercent, nameof(loadPercent));
            RequireFinite(beltSpeedMps, nameof(beltSpeedMps));
            if (loadPercent < 0 || loadPercent > 100)
                throw new ArgumentOutOfRangeException(nameof(loadPercent), "Load must be in [0, 100].");
            if (beltSpeedMps < 0)
                throw new ArgumentOutOfRangeException(nameof(beltSpeedMps), "Speed cannot be negative.");

            EquipmentId = equipmentId.Trim();
            Timestamp = timestamp;
            MotorTemperatureC = motorTemperatureC;
            LoadPercent = loadPercent;
            BeltSpeedMps = beltSpeedMps;
        }

        internal static void RequireFinite(double value, string parameterName)
        {
            if (double.IsNaN(value) || double.IsInfinity(value))
                throw new ArgumentOutOfRangeException(parameterName, "Value must be finite.");
        }
    }

    public sealed class ConveyorThresholds
    {
        public double MaxMotorTemperatureC { get; }
        public double MaxLoadPercent { get; }
        public double MaxBeltSpeedMps { get; }

        public ConveyorThresholds(double maxMotorTemperatureC, double maxLoadPercent,
            double maxBeltSpeedMps)
        {
            TelemetryReading.RequireFinite(maxMotorTemperatureC, nameof(maxMotorTemperatureC));
            TelemetryReading.RequireFinite(maxLoadPercent, nameof(maxLoadPercent));
            TelemetryReading.RequireFinite(maxBeltSpeedMps, nameof(maxBeltSpeedMps));
            if (maxLoadPercent < 0 || maxLoadPercent > 100)
                throw new ArgumentOutOfRangeException(nameof(maxLoadPercent));
            if (maxBeltSpeedMps < 0)
                throw new ArgumentOutOfRangeException(nameof(maxBeltSpeedMps));
            MaxMotorTemperatureC = maxMotorTemperatureC;
            MaxLoadPercent = maxLoadPercent;
            MaxBeltSpeedMps = maxBeltSpeedMps;
        }
    }

    public sealed class ThresholdExceedance
    {
        public string Parameter { get; }
        public string Unit { get; }
        public double ActualValue { get; }
        public double UpperLimit { get; }

        internal ThresholdExceedance(string parameter, string unit, double actualValue, double upperLimit)
        {
            Parameter = parameter;
            Unit = unit;
            ActualValue = actualValue;
            UpperLimit = upperLimit;
        }
    }

    public sealed class ConveyorState
    {
        public TelemetryReading Reading { get; }
        public IReadOnlyList<ThresholdExceedance> Exceedances { get; }
        public ConveyorStatus Status => Exceedances.Count == 0
            ? ConveyorStatus.Normal : ConveyorStatus.Deviation;

        internal ConveyorState(TelemetryReading reading, List<ThresholdExceedance> exceedances)
        {
            Reading = reading;
            Exceedances = exceedances.AsReadOnly();
        }
    }

    // This core updates a state from measurements; persistence and UI are added separately.
    public sealed class ConveyorTwin
    {
        public string EquipmentId { get; }
        public ConveyorThresholds Thresholds { get; }
        public ConveyorState Current { get; private set; }
        public ConveyorStatus Status => Current == null ? ConveyorStatus.Unknown : Current.Status;

        public ConveyorTwin(string equipmentId, ConveyorThresholds thresholds)
        {
            if (string.IsNullOrWhiteSpace(equipmentId))
                throw new ArgumentException("Equipment ID is required.", nameof(equipmentId));
            EquipmentId = equipmentId.Trim();
            Thresholds = thresholds ?? throw new ArgumentNullException(nameof(thresholds));
        }

        public ConveyorState Receive(TelemetryReading reading)
        {
            if (reading == null) throw new ArgumentNullException(nameof(reading));
            if (!string.Equals(reading.EquipmentId, EquipmentId, StringComparison.Ordinal))
                throw new ArgumentException("The reading belongs to another conveyor.", nameof(reading));
            if (Current != null && reading.Timestamp <= Current.Reading.Timestamp)
                throw new ArgumentException("Timestamp must be newer than the current reading.", nameof(reading));

            var exceedances = new List<ThresholdExceedance>();
            AddIfExceeded(exceedances, "motor_temperature_c", "C", reading.MotorTemperatureC,
                Thresholds.MaxMotorTemperatureC);
            AddIfExceeded(exceedances, "load_percent", "%", reading.LoadPercent,
                Thresholds.MaxLoadPercent);
            AddIfExceeded(exceedances, "belt_speed_mps", "m/s", reading.BeltSpeedMps,
                Thresholds.MaxBeltSpeedMps);
            Current = new ConveyorState(reading, exceedances);
            return Current;
        }

        private static void AddIfExceeded(List<ThresholdExceedance> result, string parameter,
            string unit, double value, double upperLimit)
        {
            if (value > upperLimit)
                result.Add(new ThresholdExceedance(parameter, unit, value, upperLimit));
        }
    }
}
