package frc.robot.subsystems.endeffector;

import com.ctre.phoenix6.StatusCode;
import com.ctre.phoenix6.configs.TalonFXConfiguration;
import com.ctre.phoenix6.hardware.TalonFX;
import com.ctre.phoenix6.signals.InvertedValue;
import com.ctre.phoenix6.signals.NeutralModeValue;
import edu.wpi.first.math.util.Units;
import edu.wpi.first.net.PortForwarder;
import edu.wpi.first.networktables.ConnectionInfo;
import edu.wpi.first.networktables.NetworkTable;
import edu.wpi.first.networktables.NetworkTableInstance;
import edu.wpi.first.wpilibj.DriverStation;
import edu.wpi.first.wpilibj.RobotBase;
import edu.wpi.first.wpilibj.RobotController;
import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.smartdashboard.Mechanism2d;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj.util.Color8Bit;
import static edu.wpi.first.wpilibj2.command.Commands.either;

import edu.wpi.first.wpilibj2.command.Command;
import edu.wpi.first.wpilibj2.command.SubsystemBase;
import frc.robot.ChallengeConstants;
import frc.robot.ChallengeSim;
import frc.robot.JamIndicator;
import frc.robot.RobotMap;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import org.littletonrobotics.junction.LoggedRobot;
import org.littletonrobotics.junction.Logger;
import org.littletonrobotics.junction.networktables.LoggedNetworkBoolean;
import org.littletonrobotics.junction.networktables.LoggedNetworkNumber;

/**
 * One motor driving the rollers.
 *
 * <p>
 * EASY: hold X in, hold Y out. MEDIUM: tap A pulls the cone to the end and holds it there, tap B
 * ejects. HARD: hold RT pulls in a cone that starts on the rollers, and backs it out if it jams.
 * HARDEST: hold RB, and the rollers only start once the cone's AprilTag says the cone is close. LT
 * is not a scoring mode: it measures the currents and the distance that RT needs.
 */
public class EndEffectorSubsystem extends SubsystemBase {
  // ---- Numbers to tweak on the real setup ----
  // Everything in this block is a starting value. Most are live inputs on the dashboard; the
  // ones that are not say so.

  // The hardware
  // The roller size, the gear ratio and the tag number are in ChallengeConstants.java, shared with
  // the simulator. The Limelight is found by its name while the code runs (see findLimelight).
  /** Flip this if "in" spins the rollers the wrong way. Not on the dashboard: change it here. */
  private static final boolean MOTOR_INVERTED = true;
  /** Max motor current, amps. Not on the dashboard: change it here. */
  private static final double STATOR_CURRENT_LIMIT_AMPS = 40.0;

  // Hold X / hold Y: a gentle speed, for a first try of an end effector.
  // A cube goes the opposite way to a cone, so for a cube hold Y pulls it in and hold X pushes it
  // out.
  /** Volts for hold X (positive = cone in). Hold Y runs at minus this. */
  private static final double EASY_VOLTS = 3.0;

  // Tap A (seat the cone) and hold RB
  /**
   * Volts sent to the motor while intaking. Their ejects (tap B, letting go of RB) use minus this.
   */
  private static final double INTAKE_VOLTS = 6.0;
  /**
   * The cone is at the end when the motor current reaches this, amps. A cone that hits the end
   * stops the rollers, and a stopped motor pulls all the current it is allowed. It is set a little
   * under the current limit because on the real end effector the current sometimes settles just
   * below the limit and never reaches it.
   */
  private static final double CONE_AT_END_CURRENT_AMPS = 35.0;
  /**
   * Volts kept on the rollers once the cone is at the end (positive = in), so the squeezed cone
   * can't spring back out. After tap A it stays on until another button takes the rollers or the
   * robot is disabled. After hold RB it stays on until RB is let go.
   */
  private static final double HOLD_VOLTS = 0.0;

  // Ejecting (tap B, a jammed cone, letting go of RT or RB)
  /** How long the rollers run out for a full eject, seconds. */
  private static final double EJECT_SECONDS = 1.0;

  // Hold LT (calibrate) and hold RT (pull in, back out if the cone jams). Both run slowly, so
  // there is time to look at the current while the cone is still on its way in.
  /** Volts sent to the motor in these two modes. RT's ejects use minus this. */
  private static final double SLOW_INTAKE_VOLTS = 1.5;
  /** The current is not looked at for this long after the rollers start, seconds. 0 = no wait. */
  private static final double IGNORE_SECONDS = 0.1;
  /** Motor current while a cone is being pulled in normally, amps. Hold LT measures it. */
  private static final double STEADY_CURRENT_AMPS = 13.3;
  /** Motor current with a cone jammed, amps. Hold LT measures it. */
  private static final double JAM_CURRENT_AMPS = 40.3;
  /** The cone counts as jammed this far of the way from the steady current to the jam current. */
  private static final double JAM_THRESHOLD_PERCENT = 85.0;
  /** Hold LT takes the steady current from this long before the jam began, seconds. */
  private static final double STEADY_LOOK_BACK_SECONDS = 0.1;

  // Hold RT
  /**
   * How far the rollers turn to take a cone from sitting on the rollers to the end, inches. Hold LT
   * measures it.
   */
  private static final double TRAVEL_INCHES = 7.0;
  /** Getting within this much of TRAVEL_INCHES counts as "the cone made it", inches. */
  private static final double CLOSE_ENOUGH_INCHES = 0.6;
  /**
   * The current has to be at the jam threshold for this many readings in a row before it counts as
   * jammed. The code reads the current once per loop (50 loops a second), so 2 = 0.04 s.
   */
  private static final int JAM_READINGS_IN_A_ROW = 2;

  // Hold RB (rollers only start once the cone's AprilTag is close enough)
  /**
   * Rollers start when the Limelight sees the cone's tag closer than this, inches from the camera.
   * Set it on the real setup: put the cone where the rollers should start and press
   * SetStartPointHere.
   */
  private static final double START_TAG_DISTANCE_INCHES = 24.0;
  /** Rollers stop again once the tag is this much farther than the start distance, inches. */
  private static final double STOP_EXTRA_INCHES = 1.0;
  /** The tag has to say "start" (or "stop") this many readings in a row before we believe it. */
  private static final int TAG_READINGS_IN_A_ROW = 3;

  private final TalonFX motor;

  /**
   * Looks for the motor on the CAN bus: asks CAN IDs 0 to 100 and returns the lowest one where a
   * TalonFX answers, or -1 if none does.
   */
  private static int findTalonFXCanId() {
    if (RobotBase.isSimulation()) {
      // There is no CAN bus in simulation: every TalonFX the code creates acts as if it is plugged
      // in, so asking would always say yes. So we use the real motor's CAN ID from
      // ChallengeConstants.
      return ChallengeConstants.MOTOR_CAN_ID;
    }
    // Ask every ID at once and wait once. That takes about half a second in total, instead of
    // 0.3 seconds for every ID if we asked them one at a time.
    TalonFX[] talons = new TalonFX[101];
    for (int canId = 0; canId <= 100; canId++) {
      talons[canId] = new TalonFX(canId);
    }
    Timer.delay(0.5); // a TalonFX reports in 4 times a second, so give them all time to answer
    int foundCanId = -1;
    for (int canId = 0; canId <= 100; canId++) {
      if (foundCanId == -1 && talons[canId].isConnected()) {
        foundCanId = canId;
      }
      talons[canId].close(); // done asking, so let go of it
    }
    return foundCanId;
  }

  // ---- Live inputs on the dashboard: type a new value and it applies right away ----
  // They go back to the starting values above whenever the robot code restarts.
  // They sit in one folder per mode. The numbers are only there to keep the folders and the inputs
  // in a sensible order, since the dashboard sorts by name.
  // The letter in brackets is the keyboard key for that button in the simulator.
  private static final String DASHBOARD_FOLDER = "/SmartDashboard/EndEffector/";
  private static final String EASY = "[1] Easy: hold X = in, hold Y = out/";
  private static final String MEDIUM = "[2] Medium: tap A = seat cone, tap B = eject/";
  private static final String CALIBRATE =
      "[3] Calibrate: hold LT (L) with cone on rollers = measure currents and travel/";
  private static final String HARD = "[4] Hard: hold RT (T) = slow intake, eject if jammed/";
  private static final String HARDEST = "[5] Hardest: hold RB (R) = intake once tag is close/";

  private final LoggedNetworkNumber easyVolts = input(EASY + "1 EasyVolts", EASY_VOLTS);

  private final LoggedNetworkNumber intakeVolts = input(MEDIUM + "1 IntakeVolts", INTAKE_VOLTS);
  private final LoggedNetworkNumber coneAtEndCurrentAmps =
      input(MEDIUM + "2 ConeAtEndCurrentAmps", CONE_AT_END_CURRENT_AMPS);
  private final LoggedNetworkNumber holdVolts = input(MEDIUM + "3 HoldVolts", HOLD_VOLTS);
  private final LoggedNetworkNumber ejectSeconds = input(MEDIUM + "4 EjectSeconds", EJECT_SECONDS);

  private final LoggedNetworkNumber slowIntakeVolts =
      input(CALIBRATE + "1 SlowIntakeVolts", SLOW_INTAKE_VOLTS);
  private final LoggedNetworkNumber ignoreSeconds =
      input(CALIBRATE + "2 IgnoreSeconds", IGNORE_SECONDS);
  private final LoggedNetworkNumber steadyLookBackSeconds =
      input(CALIBRATE + "3 SteadyLookBackSeconds", STEADY_LOOK_BACK_SECONDS);
  // "(measured)" = hold LT writes it. You can still type over it.
  private final LoggedNetworkNumber steadyCurrentAmps =
      input(CALIBRATE + "4 SteadyCurrentAmps (measured)", STEADY_CURRENT_AMPS);
  private final LoggedNetworkNumber jamCurrentAmps =
      input(CALIBRATE + "5 JamCurrentAmps (measured)", JAM_CURRENT_AMPS);
  private final LoggedNetworkNumber travelInches =
      input(CALIBRATE + "6 TravelInches (measured)", TRAVEL_INCHES);

  private final LoggedNetworkNumber jamThresholdPercent =
      input(HARD + "1 JamThresholdPercent", JAM_THRESHOLD_PERCENT);
  private final LoggedNetworkNumber closeEnoughInches =
      input(HARD + "2 CloseEnoughInches", CLOSE_ENOUGH_INCHES);
  private final LoggedNetworkNumber jamReadingsInARow =
      input(HARD + "3 JamReadingsInARow", JAM_READINGS_IN_A_ROW);

  /** Which AprilTag is on the cone. Starts as the one in ChallengeConstants. */
  private final LoggedNetworkNumber tagId =
      input(HARDEST + "1 TagId", ChallengeConstants.CONE_TAG_ID);
  private final LoggedNetworkNumber startTagDistanceInches =
      input(HARDEST + "2 StartTagDistanceInches", START_TAG_DISTANCE_INCHES);
  private final LoggedNetworkNumber stopExtraInches =
      input(HARDEST + "3 StopExtraInches", STOP_EXTRA_INCHES);
  private final LoggedNetworkNumber tagReadingsInARow =
      input(HARDEST + "4 TagReadingsInARow", TAG_READINGS_IN_A_ROW);
  /**
   * Set to true on the dashboard: copies the tag's distance right now into StartTagDistanceInches.
   */
  private final LoggedNetworkBoolean setStartPointHere =
      input(HARDEST + "5 SetStartPointHere", false);

  private static LoggedNetworkNumber input(String name, double startingValue) {
    return new LoggedNetworkNumber(DASHBOARD_FOLDER + name, startingValue);
  }

  private static LoggedNetworkBoolean input(String name, boolean startingValue) {
    return new LoggedNetworkBoolean(DASHBOARD_FOLDER + name, startingValue);
  }

  public EndEffectorSubsystem() {
    int canId = findTalonFXCanId();
    if (canId == -1) {
      canId = RobotMap.END_EFFECTOR_MOTOR_CAN_ID;
      DriverStation
          .reportWarning("EndEffector: no TalonFX answered on CAN IDs 0-100, so using CAN ID "
              + canId + " from RobotMap", false);
    }
    SmartDashboard.putNumber("EndEffector/MotorCanId", canId);
    motor = new TalonFX(canId);

    TalonFXConfiguration config = new TalonFXConfiguration();
    config.MotorOutput.NeutralMode = NeutralModeValue.Brake;
    config.MotorOutput.Inverted =
        MOTOR_INVERTED ? InvertedValue.Clockwise_Positive : InvertedValue.CounterClockwise_Positive;
    config.CurrentLimits.StatorCurrentLimit = STATOR_CURRENT_LIMIT_AMPS;
    config.CurrentLimits.StatorCurrentLimitEnable = true;
    // If the motor does not take these settings it keeps its old ones: maybe no brake, no current
    // limit, and the wrong direction. So say so.
    StatusCode settingsResult = motor.getConfigurator().apply(config);
    SmartDashboard.putBoolean("EndEffector/MotorSettingsOk", settingsResult.isOK());
    if (!settingsResult.isOK()) {
      DriverStation.reportWarning("EndEffector: the motor did not accept its settings ("
          + settingsResult + "). Restart the robot code.", false);
    }

    // draws the rollers, and in the simulator pretends to be the hardware (see ChallengeSim.java)
    ChallengeSim.attach(motor);
  }

  /** Hold-to-run: rollers pull the cone in while this command runs, stop when it ends. */
  public Command runInCommand() {
    return runEnd(() -> motor.setVoltage(easyVolts.get()), motor::stopMotor).withName("RunIn");
  }

  /** Hold-to-run: rollers push the cone out while this command runs, stop when it ends. */
  public Command runOutCommand() {
    return runEnd(() -> motor.setVoltage(-easyVolts.get()), motor::stopMotor).withName("RunOut");
  }

  /**
   * Tap-to-run: pull the cone in until it hits the end, then hold it there with HoldVolts until
   * another button takes the rollers.
   */
  public Command seatCommand() {
    return run(() -> motor.setVoltage(intakeVolts.get())).until(this::coneAtEnd)
        .andThen(holdCommand()).finallyDo(motor::stopMotor).withName("Seat");
  }

  /**
   * Keeps HoldVolts on the rollers so a squeezed cone can't push them back. Runs until the command
   * it is part of ends: for tap A when another button takes the rollers, for hold RB when RB is let
   * go. It starts in the same loop that the step before it ends, so the rollers are never left
   * loose in between.
   */
  private Command holdCommand() {
    return startRun(() -> motor.setVoltage(holdVolts.get()),
        () -> motor.setVoltage(holdVolts.get()));
  }

  /** True when the motor current says the cone has hit the end and stopped the rollers. */
  private boolean coneAtEnd() {
    return statorCurrentAmps() >= coneAtEndCurrentAmps.get();
  }

  /** Tap-to-run: rollers run out for EjectSeconds at the speed tap A and hold RB pull in. */
  public Command ejectCommand() {
    return ejectCommand(intakeVolts::get).withName("Eject");
  }

  /** The same, at the slow speed hold RT pulls in. */
  public Command slowEjectCommand() {
    return ejectCommand(slowIntakeVolts::get).withName("SlowEject");
  }

  /** Rollers run out for EjectSeconds, as fast as they would run in at inVolts, then stop. */
  private Command ejectCommand(DoubleSupplier inVolts) {
    double[] startSeconds = new double[1];
    return runOnce(() -> startSeconds[0] = Timer.getFPGATimestamp())
        .andThen(run(() -> motor.setVoltage(-inVolts.getAsDouble()))
            .until(() -> Timer.getFPGATimestamp() - startSeconds[0] >= ejectSeconds.get()))
        .finallyDo(motor::stopMotor);
  }

  /**
   * Hold-to-run, for a cone already held against the rollers: pull it in slowly until the rollers
   * have moved it the whole way, or until the current reaches the jam threshold. Then look at how
   * far it got. The whole way: the cone is at the end, so stop the rollers and wait for the button
   * to be let go. Short of that: the cone is jammed, so eject it. Jammed stays set until the button
   * is let go.
   */
  public Command intakeWithJamCheckCommand() {
    double[] startInches = new double[1];
    double[] startSeconds = new double[1];
    int[] highReadings = new int[1];
    BooleanSupplier wentWholeWay =
        () -> rollerInches() - startInches[0] >= travelInches.get() - closeEnoughInches.get();
    return runOnce(() -> {
      startInches[0] = rollerInches();
      startSeconds[0] = Timer.getFPGATimestamp();
      highReadings[0] = 0;
    }).andThen(run(() -> {
      motor.setVoltage(slowIntakeVolts.get());
      boolean ignoring = Timer.getFPGATimestamp() - startSeconds[0] < ignoreSeconds.get();
      if (!ignoring && statorCurrentAmps() >= jamThresholdAmps()) {
        highReadings[0]++;
      } else {
        highReadings[0] = 0;
      }
    }).until(() -> wentWholeWay.getAsBoolean() || highReadings[0] >= jamReadingsInARow.get()))
        .andThen(runOnce(() -> jammed = !wentWholeWay.getAsBoolean()))
        // jammed: eject (it stops the motor when done). Not jammed: stop the motor.
        .andThen(either(slowEjectCommand(), runOnce(motor::stopMotor), () -> jammed))
        // wait here, motor off, until the button is let go
        .andThen(idle()).finallyDo(() -> {
          motor.stopMotor();
          jammed = false;
        }).withName("IntakeJamCheck");
  }

  /** The motor current that counts as "the cone is jammed", amps. */
  private double jamThresholdAmps() {
    double steady = steadyCurrentAmps.get();
    return steady + jamThresholdPercent.get() / 100.0 * (jamCurrentAmps.get() - steady);
  }

  /**
   * Hold-to-run: measures SteadyCurrentAmps, JamCurrentAmps and TravelInches. Put a cone on the
   * rollers the way it starts for hold RT, hold the button until the cone is against the end, keep
   * holding a moment, then let go.
   */
  public Command calibrateCommand() {
    List<Double> readings = new ArrayList<>();
    List<Double> inchesAtReading = new ArrayList<>();
    double[] startSeconds = new double[1];
    double[] startInches = new double[1];
    return runOnce(() -> {
      readings.clear();
      inchesAtReading.clear();
      startSeconds[0] = Timer.getFPGATimestamp();
      startInches[0] = rollerInches();
    }).andThen(run(() -> {
      motor.setVoltage(slowIntakeVolts.get());
      if (Timer.getFPGATimestamp() - startSeconds[0] >= ignoreSeconds.get()) {
        readings.add(statorCurrentAmps());
        inchesAtReading.add(rollerInches() - startInches[0]);
      }
    })).finallyDo(() -> {
      motor.stopMotor();
      storeCalibration(readings, inchesAtReading);
    }).withName("Calibrate");
  }

  /** Calibration looks for the jam current in the last half second before the button was let go. */
  private static final int JAM_WINDOW_READINGS =
      (int) Math.round(0.5 / LoggedRobot.defaultPeriodSecs);
  /** The steady and jam currents are each the average of this many readings. */
  private static final int READINGS_TO_AVERAGE = 4;

  /**
   * Works out the steady current, the jam current and the travel from one calibration hold and
   * stores them.
   *
   * <p>
   * This is more work than a normal robot needs: with one mechanism you would look at a graph once
   * and type the numbers in. It is here because this code has to run on many end effectors in one
   * evening, so finding the numbers has to take a few seconds each time.
   *
   * @param readings the motor current once per loop for the whole hold, oldest first
   * @param inchesAtReading how far the rollers had turned since the start of the hold, at each of
   *        those readings
   */
  private void storeCalibration(List<Double> readings, List<Double> inchesAtReading) {
    int count = readings.size();
    if (count < JAM_WINDOW_READINGS) {
      return; // let go too soon to learn anything
    }
    // Jam current: the highest readings just before the button was let go.
    List<Double> lastReadings =
        new ArrayList<>(readings.subList(count - JAM_WINDOW_READINGS, count));
    Collections.sort(lastReadings);
    double jam = average(
        lastReadings.subList(JAM_WINDOW_READINGS - READINGS_TO_AVERAGE, JAM_WINDOW_READINGS));

    // When the jam began: walking back from the end, the first reading that is below the halfway
    // point between the lowest current of the hold and the jam current.
    double halfway = (Collections.min(readings) + jam) / 2.0;
    int lastBeforeJam = count - 1;
    while (lastBeforeJam > 0 && readings.get(lastBeforeJam) >= halfway) {
      lastBeforeJam--;
    }

    // Steady current: a few readings from shortly before the jam began, which is the cone being
    // pulled in normally.
    // max(0, ...): a negative number typed on the dashboard would look past the end of the readings
    int lookBackReadings =
        (int) Math.round(Math.max(0, steadyLookBackSeconds.get()) / LoggedRobot.defaultPeriodSecs);
    int steadyEnd = Math.max(READINGS_TO_AVERAGE, lastBeforeJam + 1 - lookBackReadings);
    double steady = average(readings.subList(steadyEnd - READINGS_TO_AVERAGE, steadyEnd));

    steadyCurrentAmps.set(steady);
    jamCurrentAmps.set(jam);
    // Travel: how far the rollers had turned when the jam began. That is the cone reaching the end.
    travelInches.set(inchesAtReading.get(Math.min(lastBeforeJam + 1, count - 1)));
  }

  private static double average(List<Double> values) {
    return values.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
  }

  /**
   * Hold-to-run: the rollers stay off until the tag says the cone is close, then pull it in until
   * it hits the end and hold it there, the same as tap A. Before the cone is in, they stop again if
   * the tag says it has backed away. If the tag is lost from view, they carry on with whatever they
   * were doing.
   */
  public Command intakeWhenTagCloseCommand() {
    // "Carry on if the tag is lost" only applies while RB is held. At the moment RB is pressed, a
    // cone only counts as close if the camera can see its tag right then.
    return runOnce(() -> {
      rollersRanDuringTagIntake = false;
      if (!tagVisible()) {
        coneIsClose.reset(false);
      }
    }).andThen(run(() -> {
      if (coneIsClose.get()) {
        motor.setVoltage(intakeVolts.get());
        rollersRanDuringTagIntake = true;
      } else {
        motor.stopMotor();
      }
    }).until(() -> coneIsClose.get() && coneAtEnd()))
        // hold the cone until the button is let go
        .andThen(holdCommand()).finallyDo(() -> {
          // Letting go of RB clears "cone is close", so the next press only starts the rollers once
          // the tag says close again (TagReadingsInARow readings closer than the start distance).
          coneIsClose.reset(false);
          motor.stopMotor();
        }).withName("IntakeWhenTagClose");
  }

  /** Eject, but only if the rollers ran at some point during intakeWhenTagCloseCommand. */
  public Command ejectIfTagIntakeRanCommand() {
    return ejectCommand().onlyIf(() -> rollersRanDuringTagIntake).withName("EjectIfRollersRan");
  }

  private boolean rollersRanDuringTagIntake = false;

  /**
   * Whether the tag currently says the cone is close enough for the rollers to run. Kept up to date
   * all the time, not only while RB is held, so it can be checked on the dashboard with the motor
   * off.
   */
  private final SteadyAnswer coneIsClose = new SteadyAnswer();

  /**
   * Closer than the start distance counts as a "close" reading, farther than the stop distance
   * counts as a "far" reading. In between, or with no tag in view, there is no reading at all.
   */
  private void updateConeIsClose() {
    int readingsNeeded = (int) tagReadingsInARow.get();
    double startInches = startTagDistanceInches.get();
    double stopInches = startInches + stopExtraInches.get();
    if (tagVisible() && tagDistanceInches() <= startInches) {
      coneIsClose.reading(true, readingsNeeded);
    } else if (tagVisible() && tagDistanceInches() >= stopInches) {
      coneIsClose.reading(false, readingsNeeded);
    } else {
      coneIsClose.noReading();
    }
  }

  /**
   * A yes/no answer that only changes after the opposite reading shows up several times in a row.
   */
  private static class SteadyAnswer {
    private boolean answer = false;
    private int oppositeReadingsInARow = 0;

    boolean get() {
      return answer;
    }

    void reset(boolean newAnswer) {
      answer = newAnswer;
      oppositeReadingsInARow = 0;
    }

    void reading(boolean reading, int readingsNeededToSwitch) {
      if (reading == answer) {
        oppositeReadingsInARow = 0;
      } else if (++oppositeReadingsInARow >= readingsNeededToSwitch) {
        reset(reading);
      }
    }

    void noReading() {
      oppositeReadingsInARow = 0;
    }
  }

  // ---- Limelight: all we use is "do you see the cone's tag" and "how far away is it" ----
  /** The Limelight's table, or null until one is found. */
  private NetworkTable limelight = null;
  private String limelightName = "none";
  /** The roboRIO passes the Limelight's video along on this port. */
  private static final int LIMELIGHT_VIDEO_PORT = 5800;

  /**
   * Looks for the Limelight, the same idea as the CAN ID scan for the motor: a Limelight puts its
   * numbers in a NetworkTables table named after it, and its name starts with "limelight" (for
   * example "limelight" or "limelight-three"). Takes the first such table by name. The camera can
   * connect after the robot code starts, so this keeps looking every loop until it finds one.
   */
  private void findLimelight() {
    if (limelight != null) {
      return;
    }
    NetworkTableInstance networkTables = NetworkTableInstance.getDefault();
    for (String name : new TreeSet<>(networkTables.getTable("/").getSubTables())) {
      if (name.startsWith("limelight")) {
        limelight = networkTables.getTable(name);
        limelightName = name;
        return;
      }
    }
  }

  private boolean limelightVideoShown = false;

  /**
   * Puts the Limelight's video on the dashboard under the fixed name "Limelight", whatever the
   * camera itself is called. A laptop plugged into the roboRIO by USB cannot reach the camera, so
   * the roboRIO passes the video along (port forwarding) and the dashboard is given the roboRIO's
   * addresses.
   */
  private void showLimelightVideo() {
    if (limelightVideoShown || limelight == null) {
      return;
    }
    URI cameraVideo = findLimelightVideo();
    if (cameraVideo == null) {
      return; // nothing says where the video is yet
    }
    System.out.println("Limelight video found at " + cameraVideo);
    PortForwarder.add(LIMELIGHT_VIDEO_PORT, cameraVideo.getHost(), cameraVideo.getPort());
    int team = RobotController.getTeamNumber();
    String[] roboRioNames = {"roboRIO-" + team + "-FRC.local", // by name
        "10." + team / 100 + "." + team % 100 + ".2", // over the radio
        "172.22.11.2"}; // over USB
    String[] streams = new String[roboRioNames.length];
    for (int i = 0; i < roboRioNames.length; i++) {
      streams[i] = "mjpg:" + cameraVideo.toString().replace(cameraVideo.getAuthority(),
          roboRioNames[i] + ":" + LIMELIGHT_VIDEO_PORT);
    }
    NetworkTableInstance.getDefault().getTable("CameraPublisher").getSubTable("Limelight")
        .getEntry("streams").setStringArray(streams);
    limelightVideoShown = true;
  }

  /**
   * Where the Limelight's video is, or null if nothing says yet. There are three places to find
   * out, and the first one with an answer wins.
   */
  private URI findLimelightVideo() {
    NetworkTableInstance networkTables = NetworkTableInstance.getDefault();
    // 1. the camera writes it on the dashboard, like "http://10.2.1.11:5800"
    String onDashboard = SmartDashboard.getString(limelightName + "_Stream", "");
    if (onDashboard.contains("http")) {
      return URI.create(onDashboard.substring(onDashboard.indexOf("http")));
    }
    // 2. the camera lists it with the other cameras, like "mjpg:http://10.2.1.11:5800/stream.mjpg"
    String[] listed = networkTables.getTable("CameraPublisher").getSubTable(limelightName)
        .getEntry("streams").getStringArray(new String[0]);
    if (listed.length > 0 && listed[0].contains("http")) {
      return URI.create(listed[0].substring(listed[0].indexOf("http")));
    }
    // 3. the roboRIO knows the address of everything connected to it, and a Limelight's video is
    // always on port 5800
    for (ConnectionInfo connection : networkTables.getConnections()) {
      if (connection.remote_id.toLowerCase().contains("limelight")) {
        return URI.create("http://" + connection.remote_ip + ":" + LIMELIGHT_VIDEO_PORT);
      }
    }
    return null;
  }

  /** The Limelight counts up in "hb" for as long as it is running. */
  private double lastLimelightHeartbeat = -1;
  private double lastLimelightHeartbeatSeconds = Double.NEGATIVE_INFINITY;

  /** True if the Limelight has counted up in the last half second, so it is on and connected. */
  private boolean limelightConnected() {
    if (limelight == null) {
      return false;
    }
    double heartbeat = limelight.getEntry("hb").getDouble(-1);
    if (heartbeat != lastLimelightHeartbeat) {
      lastLimelightHeartbeat = heartbeat;
      lastLimelightHeartbeatSeconds = Timer.getFPGATimestamp();
    }
    return Timer.getFPGATimestamp() - lastLimelightHeartbeatSeconds < 0.5;
  }

  /** True if the Limelight currently sees the cone's tag. */
  private boolean tagVisible() {
    if (limelight == null) {
      return false;
    }
    return limelight.getEntry("tv").getDouble(0) == 1
        && limelight.getEntry("tid").getDouble(-1) == tagId.get();
  }

  /** Straight-line distance from the camera to the tag, inches. Only meaningful if tagVisible(). */
  private double tagDistanceInches() {
    // targetpose_cameraspace = where the tag is relative to the camera: x, y, z in meters, then
    // angles
    double[] pose = limelight.getEntry("targetpose_cameraspace").getDoubleArray(new double[6]);
    return Units
        .metersToInches(Math.sqrt(pose[0] * pose[0] + pose[1] * pose[1] + pose[2] * pose[2]));
  }

  // Three lights for the simulator window, made the same way as the JAMMED light: each is an empty
  // picture that is only there for its background color. Elastic shows the same three as boxes.
  private static final Color8Bit LIGHT_GREEN = new Color8Bit(30, 200, 60);
  private static final Color8Bit LIGHT_RED = new Color8Bit(230, 30, 30);
  private static final Color8Bit LIGHT_OFF = new Color8Bit(30, 30, 30);
  /** Green while the Limelight is connected, red while it is not. */
  private final Mechanism2d limelightLight = light("LimelightConnectedLight");
  /** Green while the Limelight sees the cone's tag. */
  private final Mechanism2d tagSeenLight = light("TagSeenLight");
  /** Green while the tag says the cone is at the mouth (what hold RB waits for). */
  private final Mechanism2d coneAtMouthLight = light("ConeAtMouthLight");

  private static Mechanism2d light(String name) {
    Mechanism2d light = new Mechanism2d(1, 1);
    SmartDashboard.putData(name, light);
    return light;
  }

  /** True from the moment a jammed cone is detected until RT is let go. */
  private boolean jammed = false;

  /** Motor current, amps (always positive). */
  private double statorCurrentAmps() {
    return Math.abs(motor.getStatorCurrent().getValueAsDouble());
  }

  /**
   * How far the rollers have turned since the motor powered on, in inches of roller surface (not
   * how far the cone moved).
   */
  private double rollerInches() {
    double rollerTurns = motor.getPosition().getValueAsDouble() / ChallengeConstants.GEAR_RATIO;
    return rollerTurns * Math.PI * ChallengeConstants.ROLLER_DIAMETER_INCHES;
  }

  @Override
  public void periodic() {
    Command current = getCurrentCommand();
    String commandName = current == null ? "none" : current.getName();
    Logger.recordOutput("EndEffector/Command", commandName);
    SmartDashboard.putString("EndEffector/Command", commandName);
    findLimelight();
    showLimelightVideo();
    SmartDashboard.putString("EndEffector/LimelightName", limelightName);
    boolean limelightIsConnected = limelightConnected();
    SmartDashboard.putBoolean("EndEffector/LimelightConnected", limelightIsConnected);
    limelightLight.setBackgroundColor(limelightIsConnected ? LIGHT_GREEN : LIGHT_RED);
    Logger.recordOutput("EndEffector/AppliedVolts", motor.getMotorVoltage().getValueAsDouble());
    Logger.recordOutput("EndEffector/StatorCurrentAmps", statorCurrentAmps());
    Logger.recordOutput("EndEffector/Jammed", jammed);
    JamIndicator.setJammed(jammed);

    updateConeIsClose();

    // tag readouts, next to the Hardest inputs on the dashboard
    boolean seesTag = tagVisible();
    double tagDistance = seesTag ? tagDistanceInches() : -1.0;
    SmartDashboard.putBoolean("EndEffector/" + HARDEST + "6 TagVisible (computed)", seesTag);
    SmartDashboard.putNumber(
        "EndEffector/" + HARDEST + "7 TagDistanceInches (computed, -1 = no tag)", tagDistance);
    SmartDashboard.putBoolean("EndEffector/" + HARDEST + "8 ConeIsClose (computed)",
        coneIsClose.get());
    tagSeenLight.setBackgroundColor(seesTag ? LIGHT_GREEN : LIGHT_OFF);
    coneAtMouthLight.setBackgroundColor(coneIsClose.get() ? LIGHT_GREEN : LIGHT_OFF);
    if (setStartPointHere.get()) {
      if (seesTag) {
        startTagDistanceInches.set(tagDistance);
      }
      setStartPointHere.set(false);
    }
    Logger.recordOutput("EndEffector/MotorVelocityRPS", motor.getVelocity().getValueAsDouble());
    Logger.recordOutput("EndEffector/RollerInches", rollerInches());
    // flat lines to graph the current against
    Logger.recordOutput("EndEffector/ConeAtEndCurrentAmps", coneAtEndCurrentAmps.get());
    Logger.recordOutput("EndEffector/JamThresholdAmps", jamThresholdAmps());
    SmartDashboard.putNumber("EndEffector/" + HARD + "4 JamThresholdAmps (computed)",
        jamThresholdAmps());
  }
}
