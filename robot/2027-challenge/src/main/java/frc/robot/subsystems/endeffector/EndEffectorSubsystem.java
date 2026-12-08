package frc.robot.subsystems.endeffector;

import com.ctre.phoenix6.configs.TalonFXConfiguration;
import com.ctre.phoenix6.hardware.TalonFX;
import com.ctre.phoenix6.signals.InvertedValue;
import com.ctre.phoenix6.signals.NeutralModeValue;
import edu.wpi.first.math.util.Units;
import edu.wpi.first.networktables.NetworkTable;
import edu.wpi.first.networktables.NetworkTableInstance;
import edu.wpi.first.wpilibj.DriverStation;
import edu.wpi.first.wpilibj.RobotBase;
import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import static edu.wpi.first.wpilibj2.command.Commands.either;
import static edu.wpi.first.wpilibj2.command.Commands.none;

import edu.wpi.first.wpilibj2.command.Command;
import edu.wpi.first.wpilibj2.command.SubsystemBase;
import frc.robot.ChallengeSim;
import frc.robot.JamIndicator;
import frc.robot.RobotMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.littletonrobotics.junction.Logger;
import org.littletonrobotics.junction.networktables.LoggedNetworkBoolean;
import org.littletonrobotics.junction.networktables.LoggedNetworkNumber;

/**
 * One motor driving the rollers.
 *
 * <p>
 * EASY: hold X in, hold Y out. MEDIUM: tap A pulls the cone to the end and backs off a hair, tap B
 * ejects. HARD: hold RT pulls in a cone that starts on the rollers, and backs it out if it gets
 * stuck. HARDEST: hold RB, and the rollers only start once AprilTag 31 says the cone is close. LT
 * is not a scoring mode: it measures the currents that RT needs.
 */
public class EndEffectorSubsystem extends SubsystemBase {
  // ---- Numbers to tweak on the real setup ----
  // Everything in this block is a starting value. Most are live inputs on the dashboard; the
  // ones that are not say so.

  // The hardware
  /** Roller diameter, inches. One roller turn moves the cone pi times this far. */
  private static final double ROLLER_DIAMETER_INCHES = 2.0;
  /** Motor turns per roller turn: 12T pulley on the motor, 30T on the roller. */
  private static final double GEAR_RATIO = 30.0 / 12.0;
  /** Flip this if "in" spins the rollers the wrong way. Not on the dashboard: change it here. */
  private static final boolean MOTOR_INVERTED = true;
  /** Max motor current, amps. Not on the dashboard: change it here. */
  private static final double STATOR_CURRENT_LIMIT_AMPS = 40.0;

  // Hold X / hold Y
  /** Volts sent to the motor while intaking (positive = cone in). */
  private static final double INTAKE_VOLTS = 6.0;
  /** Volts sent to the motor while ejecting. */
  private static final double EJECT_VOLTS = -6.0;

  // Tap A (seat the cone)
  /**
   * The cone is at the end when the motor current reaches this, amps. A cone that hits the end
   * stops the rollers, and a stopped motor pulls all the current it is allowed, so this starts at
   * the current limit.
   */
  private static final double CONE_AT_END_CURRENT_AMPS = STATOR_CURRENT_LIMIT_AMPS;
  /** How far to back off after reaching the end, inches, so the cone sits just short of it. */
  private static final double BACK_OFF_INCHES = 0.3;
  /** Volts used for the small back-off move (negative = out). */
  private static final double BACK_OFF_VOLTS = -1.0;

  // Tap B (eject)
  /** How long the rollers run out for a full eject, seconds. */
  private static final double EJECT_SECONDS = 1.0;

  // Hold LT (calibrate) and hold RT (pull in, back out if the cone is stuck). Both run slowly, so
  // there is time to look at the current while the cone is still on its way in.
  /** Volts sent to the motor in these two modes. */
  private static final double SLOW_INTAKE_VOLTS = 1.5;
  /** The current is not looked at for this long after the rollers start, seconds. 0 = no wait. */
  private static final double IGNORE_SECONDS = 0.1;
  /** Motor current while a cone is being pulled in normally, amps. Hold LT measures it. */
  private static final double STEADY_CURRENT_AMPS = 3.0;
  /** Motor current with a cone stuck, amps. Hold LT measures it. */
  private static final double JAM_CURRENT_AMPS = 30.0;
  /** The cone counts as stuck this far of the way from the steady current to the jam current. */
  private static final double JAM_THRESHOLD_PERCENT = 85.0;
  /** Hold LT takes the steady current from this long before the jam began, seconds. */
  private static final double STEADY_LOOK_BACK_SECONDS = 0.1;

  // Hold RT
  /**
   * How far the rollers move a cone from the mouth to the end, inches. A cone is 12.8125 in tall;
   * rounded up a little.
   */
  private static final double TRAVEL_INCHES = 13.2;
  /** Getting within this much of TRAVEL_INCHES counts as "the cone made it", inches. */
  private static final double CLOSE_ENOUGH_INCHES = 0.6;
  /**
   * The current has to be at the jam threshold for this many readings in a row before it counts as
   * stuck. The code reads the current once per loop and a loop is 20 ms, so 2 = 0.04 s.
   */
  private static final double JAM_READINGS_IN_A_ROW = 2;

  // Hold RB (rollers only start once AprilTag 31 is close enough)
  /**
   * Rollers start when the Limelight sees tag 31 closer than this, inches from the camera. Set it
   * on the real setup: put the cone where the rollers should start and press SetStartPointHere.
   */
  private static final double START_TAG_DISTANCE_INCHES = 22.0;
  /** Rollers stop again once the tag is this much farther than the start distance, inches. */
  private static final double STOP_EXTRA_INCHES = 1.0;
  /** The tag has to say "start" (or "stop") this many readings in a row before we believe it. */
  private static final double TAG_READINGS_IN_A_ROW = 3;
  /** The AprilTag taped to the cone. */
  private static final int CONE_TAG_ID = 31;

  private final TalonFX motor;

  /** In simulation the pretend motor is at this CAN ID. */
  private static final int SIM_MOTOR_CAN_ID = 62;

  /**
   * Looks for the motor on the CAN bus: asks CAN IDs 0 to 100 and returns the lowest one where a
   * TalonFX answers, or -1 if none does.
   */
  private static int findTalonFXCanId() {
    if (RobotBase.isSimulation()) {
      // There is no CAN bus in simulation: every TalonFX the code creates acts as if it is plugged
      // in, so asking would always say yes. So we pretend the only motor is at SIM_MOTOR_CAN_ID.
      return SIM_MOTOR_CAN_ID;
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
  private static final String HARDWARE = "[0] Hardware/";
  private static final String EASY = "[1] Easy: hold X = in, hold Y = out/";
  private static final String MEDIUM = "[2] Medium: tap A = seat cone, tap B = eject/";
  private static final String CALIBRATE = "[3] Calibrate: hold LT (L) = measure jam current/";
  private static final String HARD = "[4] Hard: hold RT (T) = slow intake, eject if stuck/";
  private static final String HARDEST = "[5] Hardest: hold RB (R) = intake once tag is close/";

  private final LoggedNetworkNumber rollerDiameterInches =
      input(HARDWARE + "1 RollerDiameterInches", ROLLER_DIAMETER_INCHES);
  private final LoggedNetworkNumber gearRatio = input(HARDWARE + "2 GearRatio", GEAR_RATIO);

  private final LoggedNetworkNumber intakeVolts = input(EASY + "1 IntakeVolts", INTAKE_VOLTS);
  private final LoggedNetworkNumber ejectVolts = input(EASY + "2 EjectVolts", EJECT_VOLTS);

  private final LoggedNetworkNumber coneAtEndCurrentAmps =
      input(MEDIUM + "1 ConeAtEndCurrentAmps", CONE_AT_END_CURRENT_AMPS);
  private final LoggedNetworkNumber backOffInches =
      input(MEDIUM + "2 BackOffInches", BACK_OFF_INCHES);
  private final LoggedNetworkNumber backOffVolts = input(MEDIUM + "3 BackOffVolts", BACK_OFF_VOLTS);
  private final LoggedNetworkNumber ejectSeconds = input(MEDIUM + "4 EjectSeconds", EJECT_SECONDS);

  private final LoggedNetworkNumber slowIntakeVolts =
      input(CALIBRATE + "1 SlowIntakeVolts", SLOW_INTAKE_VOLTS);
  private final LoggedNetworkNumber ignoreSeconds =
      input(CALIBRATE + "2 IgnoreSeconds", IGNORE_SECONDS);
  private final LoggedNetworkNumber steadyCurrentAmps =
      input(CALIBRATE + "3 SteadyCurrentAmps", STEADY_CURRENT_AMPS);
  private final LoggedNetworkNumber jamCurrentAmps =
      input(CALIBRATE + "4 JamCurrentAmps", JAM_CURRENT_AMPS);
  private final LoggedNetworkNumber jamThresholdPercent =
      input(CALIBRATE + "5 JamThresholdPercent", JAM_THRESHOLD_PERCENT);
  private final LoggedNetworkNumber steadyLookBackSeconds =
      input(CALIBRATE + "6 SteadyLookBackSeconds", STEADY_LOOK_BACK_SECONDS);

  private final LoggedNetworkNumber travelInches = input(HARD + "1 TravelInches", TRAVEL_INCHES);
  private final LoggedNetworkNumber closeEnoughInches =
      input(HARD + "2 CloseEnoughInches", CLOSE_ENOUGH_INCHES);
  private final LoggedNetworkNumber jamReadingsInARow =
      input(HARD + "3 JamReadingsInARow", JAM_READINGS_IN_A_ROW);

  private final LoggedNetworkNumber startTagDistanceInches =
      input(HARDEST + "1 StartTagDistanceInches", START_TAG_DISTANCE_INCHES);
  private final LoggedNetworkNumber stopExtraInches =
      input(HARDEST + "2 StopExtraInches", STOP_EXTRA_INCHES);
  private final LoggedNetworkNumber tagReadingsInARow =
      input(HARDEST + "3 TagReadingsInARow", TAG_READINGS_IN_A_ROW);
  /**
   * Set to true on the dashboard: copies the tag's distance right now into StartTagDistanceInches.
   */
  private final LoggedNetworkBoolean setStartPointHere =
      new LoggedNetworkBoolean(DASHBOARD_FOLDER + HARDEST + "4 SetStartPointHere", false);

  private static final String DASHBOARD_FOLDER = "/SmartDashboard/EndEffector/";

  private static LoggedNetworkNumber input(String name, double startingValue) {
    return new LoggedNetworkNumber(DASHBOARD_FOLDER + name, startingValue);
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
    // The flip is for the real motor only. The simulator's pretend motor always pulls the cone in
    // on positive volts, so flipping it there would run it backwards.
    boolean inverted = MOTOR_INVERTED && RobotBase.isReal();
    config.MotorOutput.Inverted =
        inverted ? InvertedValue.Clockwise_Positive : InvertedValue.CounterClockwise_Positive;
    config.CurrentLimits.StatorCurrentLimit = STATOR_CURRENT_LIMIT_AMPS;
    config.CurrentLimits.StatorCurrentLimitEnable = true;
    motor.getConfigurator().apply(config);

    // draws the rollers, and in the simulator pretends to be the hardware (see ChallengeSim.java)
    ChallengeSim.attach(motor);
  }

  /** Hold-to-run: rollers pull the cone in while this command runs, stop when it ends. */
  public Command runInCommand() {
    return runEnd(() -> motor.setVoltage(intakeVolts.get()), motor::stopMotor).withName("RunIn");
  }

  /** Hold-to-run: rollers push the cone out while this command runs, stop when it ends. */
  public Command runOutCommand() {
    return runEnd(() -> motor.setVoltage(ejectVolts.get()), motor::stopMotor).withName("RunOut");
  }

  /** Tap-to-run: pull the cone in until it hits the end, then back off a hair and stop. */
  public Command seatCommand() {
    return run(() -> motor.setVoltage(intakeVolts.get())).until(this::coneAtEnd)
        .andThen(backOffCommand()).finallyDo(motor::stopMotor).withName("Seat");
  }

  /** True when the motor current says the cone has hit the end and stopped the rollers. */
  private boolean coneAtEnd() {
    return statorCurrentAmps() >= coneAtEndCurrentAmps.get();
  }

  /**
   * Reverse the rollers, back off BackOffInches, and stop. The rollers can't reverse instantly, so
   * the back-off is counted from the moment they actually start turning backwards.
   */
  private Command backOffCommand() {
    double[] reverseStartInches = new double[1];
    boolean[] reversed = new boolean[1];
    return runOnce(() -> reversed[0] = false).andThen(run(() -> {
      motor.setVoltage(backOffVolts.get());
      if (!reversed[0] && motor.getVelocity().getValueAsDouble() <= 0) {
        reversed[0] = true;
        reverseStartInches[0] = rollerInches();
      }
    }).until(() -> reversed[0] && reverseStartInches[0] - rollerInches() >= backOffInches.get()))
        .finallyDo(motor::stopMotor);
  }

  /** Tap-to-run: rollers run out for EjectSeconds, then stop. */
  public Command ejectCommand() {
    double[] startSeconds = new double[1];
    return runOnce(() -> startSeconds[0] = Timer.getFPGATimestamp())
        .andThen(run(() -> motor.setVoltage(ejectVolts.get()))
            .until(() -> Timer.getFPGATimestamp() - startSeconds[0] >= ejectSeconds.get()))
        .finallyDo(motor::stopMotor).withName("Eject");
  }

  /**
   * Hold-to-run, for a cone already held against the rollers: pull it in slowly until the rollers
   * have moved it the whole way, or until the current reaches the jam threshold. Then look at how
   * far it got. The whole way: the cone is at the end, so back off a hair and hold it there, the
   * same as tap A. Short of that: the cone is stuck, so eject it. Jammed stays set until the button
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
        .andThen(either(ejectCommand(), backOffCommand(), () -> jammed))
        .andThen(run(motor::stopMotor)) // wait here until the button is let go
        .finallyDo(() -> {
          motor.stopMotor();
          jammed = false;
        }).withName("IntakeJamCheck");
  }

  /** The motor current that counts as "the cone is stuck", amps. */
  private double jamThresholdAmps() {
    double steady = steadyCurrentAmps.get();
    return steady + jamThresholdPercent.get() / 100.0 * (jamCurrentAmps.get() - steady);
  }

  /**
   * Hold-to-run: measures SteadyCurrentAmps and JamCurrentAmps. Hold the button, feed a cone in
   * until it is stuck, keep holding a moment, then let go.
   */
  public Command calibrateCommand() {
    List<Double> readings = new ArrayList<>();
    double[] startSeconds = new double[1];
    return runOnce(() -> {
      readings.clear();
      startSeconds[0] = Timer.getFPGATimestamp();
    }).andThen(run(() -> {
      motor.setVoltage(slowIntakeVolts.get());
      if (Timer.getFPGATimestamp() - startSeconds[0] >= ignoreSeconds.get()) {
        readings.add(statorCurrentAmps());
      }
    })).finallyDo(() -> {
      motor.stopMotor();
      storeCalibration(readings);
    }).withName("Calibrate");
  }

  /** Calibration looks for the jam current in this many readings before the button was let go. */
  private static final int JAM_WINDOW_READINGS = 25; // 0.5 s
  /** The steady and jam currents are each the average of this many readings. */
  private static final int READINGS_TO_AVERAGE = 4;

  /**
   * Works out the steady and jam currents from one calibration hold and stores them.
   *
   * <p>
   * This is more work than a normal robot needs: with one mechanism you would look at a graph once
   * and type the two numbers in. It is here because this code has to run on many end effectors in
   * one evening, so finding the numbers has to take a few seconds each time.
   *
   * @param readings the motor current once per loop for the whole hold, oldest first
   */
  private void storeCalibration(List<Double> readings) {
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
    int lookBackReadings = (int) Math.round(Math.max(0, steadyLookBackSeconds.get()) / 0.02);
    int steadyEnd = Math.max(READINGS_TO_AVERAGE, lastBeforeJam + 1 - lookBackReadings);
    double steady = average(readings.subList(steadyEnd - READINGS_TO_AVERAGE, steadyEnd));

    steadyCurrentAmps.set(steady);
    jamCurrentAmps.set(jam);
  }

  private static double average(List<Double> values) {
    return values.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
  }

  /**
   * Hold-to-run: the rollers stay off until the tag says the cone is close, then pull it in until
   * it hits the end, back off a hair and hold, the same as tap A. Before the cone is in, they stop
   * again if the tag says it has backed away. If the tag is lost from view, they carry on with
   * whatever they were doing.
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
    }).until(() -> coneIsClose.get() && coneAtEnd())).andThen(backOffCommand())
        .andThen(run(motor::stopMotor)) // wait here until the button is let go
        .finallyDo(() -> {
          // releasing RB forgets everything, as if the robot just turned on
          coneIsClose.reset(false);
          motor.stopMotor();
        }).withName("IntakeWhenTagClose");
  }

  /** Eject, but only if the rollers ran at some point during intakeWhenTagCloseCommand. */
  public Command ejectIfTagIntakeRanCommand() {
    return either(ejectCommand(), none(), () -> rollersRanDuringTagIntake)
        .withName("EjectIfRollersRan");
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

  // ---- Limelight: all we use is "do you see tag 31" and "how far away is it" ----
  private final NetworkTable limelight =
      NetworkTableInstance.getDefault().getTable(RobotMap.LIMELIGHT_NAME);

  /** True if the Limelight currently sees the cone's tag. */
  private boolean tagVisible() {
    return limelight.getEntry("tv").getDouble(0) == 1
        && limelight.getEntry("tid").getDouble(-1) == CONE_TAG_ID;
  }

  /** Straight-line distance from the camera to the tag, inches. Only meaningful if tagVisible(). */
  private double tagDistanceInches() {
    // targetpose_cameraspace = where the tag is relative to the camera: x, y, z in meters, then
    // angles
    double[] pose = limelight.getEntry("targetpose_cameraspace").getDoubleArray(new double[6]);
    return Units
        .metersToInches(Math.sqrt(pose[0] * pose[0] + pose[1] * pose[1] + pose[2] * pose[2]));
  }

  /** True from the moment a stuck cone is detected until RT is let go. */
  private boolean jammed = false;

  /** Motor current, amps (always positive). */
  private double statorCurrentAmps() {
    return Math.abs(motor.getStatorCurrent().getValueAsDouble());
  }

  /** How far the rollers have turned since the motor powered on, in inches of cone travel. */
  private double rollerInches() {
    double rollerTurns = motor.getPosition().getValueAsDouble() / gearRatio.get();
    return rollerTurns * Math.PI * rollerDiameterInches.get();
  }

  @Override
  public void periodic() {
    Command current = getCurrentCommand();
    Logger.recordOutput("EndEffector/Command", current == null ? "none" : current.getName());
    Logger.recordOutput("EndEffector/AppliedVolts", motor.getMotorVoltage().getValueAsDouble());
    Logger.recordOutput("EndEffector/StatorCurrentAmps", statorCurrentAmps());
    Logger.recordOutput("EndEffector/Jammed", jammed);
    JamIndicator.setJammed(jammed);

    updateConeIsClose();

    // tag readouts, next to the Hardest inputs on the dashboard
    boolean seesTag = tagVisible();
    double tagDistance = seesTag ? tagDistanceInches() : -1.0;
    SmartDashboard.putBoolean("EndEffector/" + HARDEST + "5 TagVisible", seesTag);
    SmartDashboard.putNumber("EndEffector/" + HARDEST + "6 TagDistanceInches (-1 = no tag)",
        tagDistance);
    SmartDashboard.putBoolean("EndEffector/" + HARDEST + "7 ConeIsClose", coneIsClose.get());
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
    SmartDashboard.putNumber("EndEffector/" + CALIBRATE + "7 JamThresholdAmps", jamThresholdAmps());
  }
}
