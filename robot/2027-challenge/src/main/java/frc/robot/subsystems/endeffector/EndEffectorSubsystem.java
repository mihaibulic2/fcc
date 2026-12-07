package frc.robot.subsystems.endeffector;

import com.ctre.phoenix6.configs.TalonFXConfiguration;
import com.ctre.phoenix6.hardware.TalonFX;
import com.ctre.phoenix6.signals.InvertedValue;
import com.ctre.phoenix6.signals.NeutralModeValue;
import edu.wpi.first.math.system.plant.DCMotor;
import edu.wpi.first.math.system.plant.LinearSystemId;
import edu.wpi.first.math.util.Units;
import edu.wpi.first.networktables.NetworkTable;
import edu.wpi.first.networktables.NetworkTableInstance;
import edu.wpi.first.wpilibj.DriverStation;
import edu.wpi.first.wpilibj.RobotBase;
import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.simulation.DCMotorSim;
import edu.wpi.first.wpilibj.smartdashboard.SmartDashboard;
import edu.wpi.first.wpilibj.util.Color8Bit;
import static edu.wpi.first.wpilibj2.command.Commands.either;
import static edu.wpi.first.wpilibj2.command.Commands.none;

import edu.wpi.first.wpilibj2.command.Command;
import edu.wpi.first.wpilibj2.command.SubsystemBase;
import frc.robot.JamIndicator;
import frc.robot.RobotMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.littletonrobotics.junction.Logger;
import org.littletonrobotics.junction.mechanism.LoggedMechanism2d;
import org.littletonrobotics.junction.mechanism.LoggedMechanismLigament2d;
import org.littletonrobotics.junction.mechanism.LoggedMechanismRoot2d;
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
  private static final boolean MOTOR_INVERTED = false;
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
    config.MotorOutput.Inverted =
        MOTOR_INVERTED ? InvertedValue.Clockwise_Positive : InvertedValue.CounterClockwise_Positive;
    config.CurrentLimits.StatorCurrentLimit = STATOR_CURRENT_LIMIT_AMPS;
    config.CurrentLimits.StatorCurrentLimitEnable = true;
    motor.getConfigurator().apply(config);


    buildMechanism2d();
    if (RobotBase.isSimulation()) {
      buildSimPicture();
    }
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
    if (RobotBase.isSimulation()) {
      // the pretend motor's current, capped the way the real current limit caps it
      return Math.min(Math.abs(motorSim.getCurrentDrawAmps()), STATOR_CURRENT_LIMIT_AMPS);
    }
    return Math.abs(motor.getStatorCurrent().getValueAsDouble());
  }

  /** How far the rollers have turned since the motor powered on, in inches of cone travel. */
  private double rollerInches() {
    double rollerTurns = motor.getPosition().getValueAsDouble() / gearRatio.get();
    return rollerTurns * Math.PI * rollerDiameterInches.get();
  }

  @Override
  public void periodic() {
    double rollerRotations = motor.getPosition().getValueAsDouble() / gearRatio.get();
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

    // Drawn at 1/10 speed, otherwise the spokes spin too fast to see which way they turn.
    for (int i = 0; i < spokes.length; i++) {
      spokes[i].setAngle(spokeDirection[i] * rollerRotations * 360.0 / 10.0);
    }
    Logger.recordOutput("EndEffector/Mechanism", mechanism);
  }

  // ---- 2D picture: side view, laid out like the real end effector. Sizes are in meters. ----
  // The cone comes in from the lower right, tip first, heading up and to the left. One roller sits
  // on the upper side of the cone and two on the lower side, and the two sides turn opposite ways.
  private static final double PICTURE_WIDTH = 0.78;
  private static final double PICTURE_HEIGHT = 0.90;
  /** Direction the cone travels when it is pulled in, degrees (0 = right, 90 = up). */
  private static final double IN_ANGLE_DEG = 122.6;
  /** Where the cone's tip first meets the rollers. */
  private static final double MOUTH_X = 0.36;
  private static final double MOUTH_Y = 0.54;
  private static final double ROLLER_RADIUS = Units.inchesToMeters(1.0);

  private final LoggedMechanism2d mechanism = new LoggedMechanism2d(PICTURE_WIDTH, PICTURE_HEIGHT);
  private final LoggedMechanismLigament2d[] spokes = new LoggedMechanismLigament2d[3];
  /** +1 for rollers that turn counter-clockwise on intake, -1 for clockwise. */
  private final double[] spokeDirection = {-1, +1, -1};
  /** Center of the lowest roller: straight below the middle one. It is there for cubes. */
  private static final double[] CUBE_ROLLER_CENTER =
      {picturePoint(0.03, 0.09)[0], picturePoint(0.03, 0.09)[1] - 0.075};
  /** Center of the square bar the cube gets pressed against, below the lowest roller. */
  private static final double[] SQUARE_BAR_CENTER =
      {CUBE_ROLLER_CENTER[0], CUBE_ROLLER_CENTER[1] - 0.12};

  /**
   * A point "along" meters further in than the mouth and "across" meters to the cone's lower side.
   */
  private static double[] picturePoint(double along, double across) {
    double in = Math.toRadians(IN_ANGLE_DEG);
    return new double[] {MOUTH_X + along * Math.cos(in) - across * Math.sin(in),
        MOUTH_Y + along * Math.sin(in) + across * Math.cos(in)};
  }

  private void buildMechanism2d() {
    double gap = 0.09; // roller centers sit this far to either side of the cone's path
    double[][] centers = {picturePoint(0.02, -gap), // top roller: upper side of the cone
        picturePoint(0.03, gap), // middle roller: lower side of the cone
        CUBE_ROLLER_CENTER // lowest roller: for cubes
    };
    // the square bar, drawn as a diamond like in the sketch
    double barHalf = 0.018;
    LoggedMechanismLigament2d bar =
        mechanism.getRoot("SquareBar", SQUARE_BAR_CENTER[0], SQUARE_BAR_CENTER[1] - barHalf)
            .append(new LoggedMechanismLigament2d("Bar0", barHalf * Math.sqrt(2), 45, 6,
                new Color8Bit(150, 160, 175)));
    for (int k = 1; k < 4; k++) {
      bar = bar.append(new LoggedMechanismLigament2d("Bar" + k, barHalf * Math.sqrt(2), 90, 6,
          new Color8Bit(150, 160, 175)));
    }
    Color8Bit rimColor = new Color8Bit(150, 160, 175);
    Color8Bit spokeColor = new Color8Bit(255, 255, 255);
    int sides = 16;
    for (int i = 0; i < 3; i++) {
      // the round outline: a chain of short straight pieces
      double sideLength = 2 * ROLLER_RADIUS * Math.sin(Math.PI / sides);
      LoggedMechanismLigament2d piece =
          mechanism.getRoot("Rim" + i, centers[i][0] + ROLLER_RADIUS, centers[i][1])
              .append(new LoggedMechanismLigament2d("Rim" + i + "_0", sideLength,
                  90 + 180.0 / sides, 3, rimColor));
      for (int k = 1; k < sides; k++) {
        piece = piece.append(new LoggedMechanismLigament2d("Rim" + i + "_" + k, sideLength,
            360.0 / sides, 3, rimColor));
      }
      // the spoke turns with the roller so you can see it spin
      spokes[i] = mechanism.getRoot("Roller" + i, centers[i][0], centers[i][1])
          .append(new LoggedMechanismLigament2d("Spoke" + i, ROLLER_RADIUS, 0, 4, spokeColor));
    }
  }

  // ---- Simulation only: a pretend motor and a pretend game piece, so this runs on a laptop ----
  // None of this runs on the real robot.
  /** How far a cone goes in before it hits the end, inches (one cone height). */
  private static final double SIM_CONE_END_DEPTH_INCHES = 12.8125;
  /** How far a cube goes in before it is fully held, inches. */
  private static final double SIM_CUBE_END_DEPTH_INCHES = 4.0;
  /** Roller is 2 in across, so one roller turn moves the piece this many inches. */
  private static final double SIM_INCHES_PER_ROLLER_TURN = 2.0 * Math.PI;

  private static final int NONE = 0;
  private static final int CONE = 1;
  private static final int CUBE = 2;
  private int simPiece = NONE; // the c key steps through cone, cube, none
  private boolean simCrooked = false; // the j key puts in a cone that gets stuck partway
  /**
   * How far the cone's tip is from the rollers, inches. Up/down arrow keys move it. 0 = touching.
   */
  private double simAwayInches = 0.0;
  /** Where the c key puts a new cone: this far from the rollers, inches. */
  private static final double SIM_CONE_PLACED_AWAY_INCHES = 3.0;
  /** Pretend camera-to-tag distance when the cone's tip is just touching the rollers, inches. */
  private static final double SIM_TAG_DISTANCE_WHEN_TOUCHING_INCHES = 20.0;
  /** How far a crooked cone gets before it sticks, inches. */
  private static final double SIM_CROOKED_STUCK_DEPTH_INCHES = 4.0;
  private double simDepthInches = 0.0; // 0 = just touching the rollers
  private double simLastRollerTurns = 0.0;
  private LoggedMechanismRoot2d simConeRoot;

  // Cone drawn on its side, tip first: narrow at the tip, wide at the base, with its square foot.
  private static final double CONE_LENGTH = Units.inchesToMeters(12.8125);
  private static final double CONE_TIP_HALF = 0.02;
  private static final double CONE_BASE_HALF = 0.06;
  private static final double CONE_FOOT_HALF = Units.inchesToMeters(8.375 / 2);
  private static final double CONE_SIDE = Math.hypot(CONE_LENGTH, CONE_BASE_HALF - CONE_TIP_HALF);
  private static final double CONE_SLOPE_DEG =
      Math.toDegrees(Math.atan2(CONE_BASE_HALF - CONE_TIP_HALF, CONE_LENGTH));
  private static final double[] CONE_PIECE_LENGTHS =
      {2 * CONE_TIP_HALF, CONE_SIDE, 2 * CONE_BASE_HALF, CONE_SIDE, 2 * CONE_FOOT_HALF};

  private LoggedMechanismRoot2d simFootRoot;
  private final LoggedMechanismLigament2d[] simConePieces = new LoggedMechanismLigament2d[5];

  private void buildSimPicture() {
    // red line = the end the cone stops against
    double[] end = picturePoint(Units.inchesToMeters(SIM_CONE_END_DEPTH_INCHES), 0.10);
    mechanism.getRoot("End", end[0], end[1]).append(new LoggedMechanismLigament2d("EndLine", 0.20,
        IN_ANGLE_DEG + 270, 4, new Color8Bit(230, 40, 40)));
    // orange outline = the cone, drawn only when one is present (lengths are 0 until then)
    Color8Bit orange = new Color8Bit(255, 150, 20);
    simConeRoot = mechanism.getRoot("Cone", MOUTH_X, MOUTH_Y);
    simConePieces[0] =
        simConeRoot.append(new LoggedMechanismLigament2d("Tip", 0, IN_ANGLE_DEG + 90, 5, orange));
    simConePieces[1] = simConePieces[0]
        .append(new LoggedMechanismLigament2d("Bottom", 0, 90 - CONE_SLOPE_DEG, 5, orange));
    simConePieces[2] = simConePieces[1]
        .append(new LoggedMechanismLigament2d("Base", 0, 90 + CONE_SLOPE_DEG, 5, orange));
    simConePieces[3] = simConePieces[2]
        .append(new LoggedMechanismLigament2d("Top", 0, 90 + CONE_SLOPE_DEG, 5, orange));
    simFootRoot = mechanism.getRoot("ConeFoot", MOUTH_X, MOUTH_Y);
    simConePieces[4] =
        simFootRoot.append(new LoggedMechanismLigament2d("Foot", 0, IN_ANGLE_DEG + 270, 8, orange));
    // purple square = the cube, sucked in from the right between the lowest roller and the bar
    Color8Bit purple = new Color8Bit(160, 90, 255);
    simCubeRoot = mechanism.getRoot("Cube", 0, 0);
    simCubeSides[0] = simCubeRoot.append(new LoggedMechanismLigament2d("Cube0", 0, 0, 5, purple));
    for (int k = 1; k < 4; k++) {
      simCubeSides[k] =
          simCubeSides[k - 1].append(new LoggedMechanismLigament2d("Cube" + k, 0, 90, 5, purple));
    }
  }

  /** Cube is drawn squished to this size, meters. */
  private static final double CUBE_DRAWN_SIZE = 0.12;

  private LoggedMechanismRoot2d simCubeRoot;
  private final LoggedMechanismLigament2d[] simCubeSides = new LoggedMechanismLigament2d[4];

  private void updateSimPiece() {
    // c key (keyboard joystick on slot 5, button 1) steps through: cone, cube, nothing
    if (DriverStation.isJoystickConnected(5) && DriverStation.getStickButtonPressed(5, 1)) {
      simPiece = (simPiece + 1) % 3;
      simDepthInches = 0.0;
      simCrooked = false;
      simAwayInches = SIM_CONE_PLACED_AWAY_INCHES; // up arrow slides it onto the rollers
    }
    // j key (button 2) puts a crooked cone against the rollers
    if (DriverStation.isJoystickConnected(5) && DriverStation.getStickButtonPressed(5, 2)) {
      simPiece = CONE;
      simDepthInches = 0.0;
      simAwayInches = 0.0;
      simCrooked = true;
    }
    // up / down arrow keys (buttons 3 and 4) slide a cone toward / away from the rollers
    if (DriverStation.isJoystickConnected(5) && simPiece == CONE && simDepthInches <= 0) {
      if (DriverStation.getStickButton(5, 3)) {
        simAwayInches = Math.max(0, simAwayInches - 6.0 * 0.02);
      }
      if (DriverStation.getStickButton(5, 4)) {
        simAwayInches = Math.min(8.0, simAwayInches + 6.0 * 0.02);
      }
    }
    if (simPiece != CONE) {
      simAwayInches = 0;
    }
    double turns = motorSim.getAngularPositionRotations();
    double deltaTurns = turns - simLastRollerTurns;
    simLastRollerTurns = turns;
    if (simAwayInches > 0) {
      deltaTurns = 0; // not touching: the rollers can't move it
    }
    double endDepth = simPiece == CUBE ? SIM_CUBE_END_DEPTH_INCHES : SIM_CONE_END_DEPTH_INCHES;
    if (simPiece != NONE) {
      simDepthInches += deltaTurns * SIM_INCHES_PER_ROLLER_TURN;
      if (simDepthInches >= endDepth && deltaTurns > 0) {
        // at the end: the piece stops and it stops the rollers with it, so the current shoots up
        simDepthInches = endDepth;
        motorSim.setAngularVelocity(0);
      }
      if (simCrooked && simDepthInches >= SIM_CROOKED_STUCK_DEPTH_INCHES && deltaTurns > 0) {
        // stuck: the cone stops and it stops the rollers with it, so the current shoots up
        simDepthInches = SIM_CROOKED_STUCK_DEPTH_INCHES;
        motorSim.setAngularVelocity(0);
      }
      if (simDepthInches < -0.5) {
        simPiece = NONE; // pushed back out past the rollers: gone
      }
    }
    double depth = Units.inchesToMeters(simDepthInches - simAwayInches);

    // pretend Limelight: it sees tag 31 on the cone until the cone is a few inches into the rollers
    boolean simSeesTag = simPiece == CONE && simDepthInches < 3.0;
    limelight.getEntry("tv").setDouble(simSeesTag ? 1 : 0);
    limelight.getEntry("tid").setDouble(simSeesTag ? CONE_TAG_ID : -1);
    double simTagMeters = Units
        .inchesToMeters(SIM_TAG_DISTANCE_WHEN_TOUCHING_INCHES + simAwayInches - simDepthInches);
    limelight.getEntry("targetpose_cameraspace")
        .setDoubleArray(new double[] {0, 0, simSeesTag ? simTagMeters : 0, 0, 0, 0});

    double[] tipCorner = picturePoint(depth, -CONE_TIP_HALF);
    double[] footCorner = picturePoint(depth - CONE_LENGTH, CONE_FOOT_HALF);
    simConeRoot.setPosition(tipCorner[0], tipCorner[1]);
    simFootRoot.setPosition(footCorner[0], footCorner[1]);
    for (int i = 0; i < simConePieces.length; i++) {
      simConePieces[i].setLength(simPiece == CONE ? CONE_PIECE_LENGTHS[i] : 0.0);
      simConePieces[i]
          .setColor(simCrooked ? new Color8Bit(255, 60, 60) : new Color8Bit(255, 150, 20));
    }

    // cube: its left edge starts just right of the lowest roller and moves left as it is pulled in
    double cubeMidY = (CUBE_ROLLER_CENTER[1] + SQUARE_BAR_CENTER[1]) / 2;
    simCubeRoot.setPosition(CUBE_ROLLER_CENTER[0] + 0.02 - depth, cubeMidY - CUBE_DRAWN_SIZE / 2);
    for (LoggedMechanismLigament2d side : simCubeSides) {
      side.setLength(simPiece == CUBE ? CUBE_DRAWN_SIZE : 0.0);
    }

    Logger.recordOutput("EndEffector/Sim/Piece",
        simPiece == CONE ? (simCrooked ? "crooked cone" : "cone")
            : simPiece == CUBE ? "cube" : "none");
    Logger.recordOutput("EndEffector/Sim/GapToEndInches",
        simPiece == NONE ? -1.0 : endDepth - simDepthInches);
  }

  private final DCMotorSim motorSim =
      new DCMotorSim(LinearSystemId.createDCMotorSystem(DCMotor.getFalcon500(1), 0.001, GEAR_RATIO),
          DCMotor.getFalcon500(1));

  @Override
  public void simulationPeriodic() {
    var simState = motor.getSimState();
    simState.setSupplyVoltage(12.0);
    motorSim.setInputVoltage(simState.getMotorVoltage());
    motorSim.update(0.02);
    simState.setRawRotorPosition(motorSim.getAngularPositionRotations() * GEAR_RATIO);
    simState.setRotorVelocity(motorSim.getAngularVelocityRPM() / 60.0 * GEAR_RATIO);
    updateSimPiece();
  }
}
