using System;
using System.Globalization;
using System.IO;
using System.Text;
using IndustrialDigitalTwin.Core;

internal static class ConveyorDemo
{
    private const string Header = "equipment_id,timestamp,motor_temperature_c,load_percent,belt_speed_mps";
    private static readonly DateTimeOffset Start = new DateTimeOffset(2026, 10, 3, 10, 0, 0, TimeSpan.FromHours(3));

    private static int Main(string[] args)
    {
        Console.OutputEncoding = Encoding.UTF8;
        try
        {
            RunChecks();
            if (args.Length != 1) throw new ArgumentException("Pass the telemetry CSV path.");
            RunDemo(args[0]);
            return 0;
        }
        catch (Exception error)
        {
            Console.Error.WriteLine("FAILED: " + error.Message);
            return 1;
        }
    }

    private static ConveyorTwin NewTwin() => new ConveyorTwin("CONVEYOR-01", new ConveyorThresholds(70, 80, 1.5));

    private static TelemetryReading Reading(int seconds, double temperature = 45,
        double load = 40, double speed = 1, string id = "CONVEYOR-01")
        => new TelemetryReading(id, Start.AddSeconds(seconds), temperature, load, speed);

    private static void RunChecks()
    {
        var twin = NewTwin();
        Check(twin.Status == ConveyorStatus.Unknown, "No data must have Unknown status.");
        Check(twin.Receive(Reading(0)).Status == ConveyorStatus.Normal, "Normal readings.");
        Check(twin.Receive(Reading(1, 70, 80, 1.5)).Exceedances.Count == 0, "Equality to limits is permitted.");
        var temperature = twin.Receive(Reading(2, 70.01));
        Check(temperature.Exceedances.Count == 1 && temperature.Exceedances[0].Parameter == "motor_temperature_c",
            "Temperature crossing.");
        var load = twin.Receive(Reading(3, load: 80.01));
        Check(load.Exceedances.Count == 1 && load.Exceedances[0].Parameter == "load_percent", "Load crossing.");
        var speed = twin.Receive(Reading(4, speed: 1.51));
        Check(speed.Exceedances.Count == 1 && speed.Exceedances[0].Parameter == "belt_speed_mps", "Speed crossing.");
        Check(twin.Receive(Reading(5, 85, 95, 1.8)).Exceedances.Count == 3, "Simultaneous crossings.");
        Check(twin.Receive(Reading(6)).Status == ConveyorStatus.Normal, "Recovery to normal state.");
        Check(temperature.Status == ConveyorStatus.Deviation && temperature.Reading.Timestamp == Start.AddSeconds(2),
            "Previously returned states must remain unchanged.");

        var last = twin.Current;
        ExpectArgumentError(() => twin.Receive(Reading(7, id: "OTHER")), "Wrong equipment.");
        ExpectArgumentError(() => twin.Receive(Reading(6)), "Duplicate timestamp.");
        ExpectArgumentError(() => twin.Receive(Reading(5)), "Out-of-order timestamp.");
        // Same instant represented with a different offset must also be rejected.
        ExpectArgumentError(() => twin.Receive(new TelemetryReading("CONVEYOR-01",
            last.Reading.Timestamp.ToOffset(TimeSpan.Zero), 45, 40, 1)), "Equivalent timestamp.");
        ExpectArgumentError(() => twin.Receive(null), "Missing reading.");
        ExpectArgumentError(() => twin.Receive(Reading(7, double.NaN)), "NaN cannot overwrite state.");
        ExpectArgumentError(() => Reading(7, load: double.PositiveInfinity), "Infinite load.");
        ExpectArgumentError(() => Reading(7, speed: double.NegativeInfinity), "Infinite speed.");
        ExpectArgumentError(() => Reading(7, load: 101), "Load above 100 percent.");
        ExpectArgumentError(() => Reading(7, load: -1), "Negative load.");
        ExpectArgumentError(() => Reading(7, speed: -1), "Negative speed.");
        ExpectArgumentError(() => Reading(7, id: " "), "Missing equipment ID.");
        Check(ReferenceEquals(last, twin.Current), "Invalid input must preserve the last correct state.");
        Console.WriteLine("PASS: telemetry validation, threshold boundaries, recovery and state preservation.");
    }

    private static void RunDemo(string path)
    {
        var lines = File.ReadAllLines(path, Encoding.UTF8);
        if (lines.Length < 2 || lines[0] != Header)
            throw new FormatException("CSV must contain the documented header and at least one reading.");

        var twin = NewTwin();
        int count = 0, deviations = 0;
        Console.WriteLine("MODEL DATA - thresholds are illustrative: 70 C, 80 percent, 1.5 m/s.");
        for (int i = 1; i < lines.Length; i++)
        {
            if (string.IsNullOrWhiteSpace(lines[i])) continue;
            var fields = lines[i].Split(',');
            if (fields.Length != 5) throw new FormatException("Wrong field count on CSV line " + (i + 1));
            var reading = new TelemetryReading(fields[0],
                DateTimeOffset.ParseExact(fields[1], "yyyy-MM-dd'T'HH:mm:sszzz", CultureInfo.InvariantCulture),
                double.Parse(fields[2], CultureInfo.InvariantCulture),
                double.Parse(fields[3], CultureInfo.InvariantCulture),
                double.Parse(fields[4], CultureInfo.InvariantCulture));
            var state = twin.Receive(reading);
            count++;
            if (state.Status == ConveyorStatus.Deviation) deviations++;
            Console.WriteLine(reading.Timestamp.ToString("o") + " " + state.Status);
            foreach (var exceedance in state.Exceedances)
                Console.WriteLine(string.Format(CultureInfo.InvariantCulture, "  {0}: {1} > {2} {3}",
                    exceedance.Parameter, exceedance.ActualValue, exceedance.UpperLimit, exceedance.Unit));
        }
        if (count == 0) throw new FormatException("CSV has no measurements.");
        Console.WriteLine("SUMMARY: readings=" + count + ", readings_with_deviation=" + deviations
            + ", final_status=" + twin.Status);
    }

    private static void Check(bool condition, string message)
    {
        if (!condition) throw new InvalidOperationException(message);
    }

    private static void ExpectArgumentError(Action action, string message)
    {
        try { action(); }
        catch (ArgumentException) { return; }
        throw new InvalidOperationException("Expected rejection: " + message);
    }
}
