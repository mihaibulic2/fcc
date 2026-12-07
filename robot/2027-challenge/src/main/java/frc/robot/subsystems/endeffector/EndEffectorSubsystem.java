package frc.robot.subsystems.endeffector;

import com.ctre.phoenix6.configs.TalonFXConfiguration;
import com.ctre.phoenix6.hardware.TalonFX;
import com.ctre.phoenix6.signals.NeutralModeValue;
import edu.wpi.first.math.system.plant.DCMotor;
import edu.wpi.first.math.system.plant.LinearSystemId;
import edu.wpi.first.math.util.Units;
import edu.wpi.first.wpilibj.DriverStation;
import edu.wpi.first.wpilibj.RobotBase;
import edu.wpi.first.wpilibj.Timer;
import edu.wpi.first.wpilibj.simulation.DCMotorSim;
import edu.wpi.first.wpilibj.util.Color8Bit;
import static edu.wpi.first.wpilibj2.command.Commands.either;

import edu.wpi.first.wpilibj2.command.Command;
import edu.wpi.first.wpilibj2.command.SubsystemBase;
import frc.robot.RobotMap;
import org.littletonrobotics.junction.Logger;
import org.littletonrobotics.junction.mechanism.LoggedMechanism2d;
import org.littletonrobotics.junction.mechanism.LoggedMechanismLigament2d;
import org.littletonrobotics.junction.mechanism.LoggedMechanismRoot2d;
import org.littletonrobotics.junction.networktables.LoggedNetworkNumber;

/**
 * One motor driving the rollers.
 *
 * <p>
 * EASY: hold X in, hold Y out. MEDIUM: tap A pulls the cone to the end and backs off a hair, tap B
 * ejects.
 */
public class EndEffectorSubsystem extends SubsystemBase {
  // ---- Numbers to tweak on the real setup ----
  /** Volts sent to the motor while intaking (positive = cone in). Starting value. */
  private static final double INTAKE_VOLTS = 6.0;
  /** Volts sent to the motor while ejecting. Starting value. */
  private static final double EJECT_VOLTS = -6.0;
  /** Motor turns per roller turn: 12T pulley on the motor, 30T on the roller. */
  private static final double GEAR_RATIO = 30.0 / 12.0;
  /** Flip this if "in" spins the rollers the wrong way. */
  private static final boolean MOTOR_INVERTED = false;
  /** Max motor current, amps. */
  private static final double STATOR_CURRENT_LIMIT_AMPS = 40.0;

  // Tap A (seat the cone). Starting values; all four below are live inputs on the dashboard.
  /**
   * Roller turns from tapping A (cone held against the rollers) until the cone is at the end. A
   * cone is 12.8125 in tall and a 2 in roller moves it 6.2832 in per turn, so 12.8125 / 6.2832 =
   * 2.04 turns. Rounded up a little so the cone always reaches the end; the rollers slip against
   * it.
   */
  private static final double TRAVEL_ROLLER_TURNS = 2.1;
  /** Roller turns to back off after reaching the end, so the cone sits just short of it. */
  private static final double BACK_OFF_ROLLER_TURNS = 0.05;
  /** Volts used for the small back-off move (negative = out). */
  private static final double BACK_OFF_VOLTS = -1.0;

  // Tap B (eject)
  /** How long the rollers run out for a full eject, seconds. */
  private static final double EJECT_SECONDS = 1.0;

  // Hold RT (pull in, back out if the cone is stuck). Starting values; live inputs on the
  // dashboard.
  /** Motor current that means the cone is stuck, amps. Must be below the current limit above. */
  private static final double JAM_CURRENT_AMPS = 15.0;
  /**
   * The current has to be above JAM_CURRENT_AMPS for this many readings in a row before it counts
   * as stuck. The code reads the current once per loop and a loop is 20 ms, so 2 = 0.04 s.
   */
  private static final double JAM_LOOPS = 2;
  /** Ignore the current for this long after the rollers start, since starting up is a big spike. */
  private static final double SPIN_UP_IGNORE_SECONDS = 0.25;

  private final TalonFX motor = new TalonFX(RobotMap.END_EFFECTOR_MOTOR_CAN_ID);

  // ---- Live inputs on the dashboard: type a new value and it applies right away ----
  // They go back to the starting values above whenever the robot code restarts.
  // They sit in one folder per level (Easy, Medium, Hard). The numbers are only there to keep the
  // folders and the inputs in a sensible order, since the dashboard sorts by name.
  private final LoggedNetworkNumber intakeVolts = input("1 Easy/1 IntakeVolts", INTAKE_VOLTS);
  private final LoggedNetworkNumber ejectVolts = input("1 Easy/2 EjectVolts", EJECT_VOLTS);
  private final LoggedNetworkNumber travelRollerTurns =
      input("2 Medium/1 TravelRollerTurns", TRAVEL_ROLLER_TURNS);
  private final LoggedNetworkNumber backOffRollerTurns =
      input("2 Medium/2 BackOffRollerTurns", BACK_OFF_ROLLER_TURNS);
  private final LoggedNetworkNumber backOffVolts = input("2 Medium/3 BackOffVolts", BACK_OFF_VOLTS);
  private final LoggedNetworkNumber ejectSeconds = input("2 Medium/4 EjectSeconds", EJECT_SECONDS);

  private final LoggedNetworkNumber jamCurrentAmps =
      input("3 Hard/2 JamCurrentAmps", JAM_CURRENT_AMPS);
  private final LoggedNetworkNumber jamLoops = input("3 Hard/3 JamLoops", JAM_LOOPS);
  private final LoggedNetworkNumber spinUpIgnoreSeconds =
      input("3 Hard/1 SpinUpIgnoreSeconds", SPIN_UP_IGNORE_SECONDS);

  private static LoggedNetworkNumber input(String name, double startingValue) {
    return new LoggedNetworkNumber("/SmartDashboard/EndEffector/" + name, startingValue);
  }

  public EndEffectorSubsystem() {
    TalonFXConfiguration config = new TalonFXConfiguration();
    config.MotorOutput.NeutralMode = NeutralModeValue.Brake;
    config.MotorOutput.Inverted =
        MOTOR_INVERTED ? com.ctre.phoenix6.signals.InvertedValue.Clockwise_Positive
            : com.ctre.phoenix6.signals.InvertedValue.CounterClockwise_Positive;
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

  /**
   * Tap-to-run: pull the cone in until the rollers have turned TravelRollerTurns, then reverse,
   * back off BackOffRollerTurns and stop.
   *
   * <p>
   * The rollers can't reverse instantly, so the back-off is counted from the moment they actually
   * start turning backwards, not from the moment we ask them to.
   */
  public Command seatCommand() {
    double[] startTurns = new double[1];
    return runOnce(() -> startTurns[0] = rollerTurns())
        .andThen(run(() -> motor.setVoltage(intakeVolts.get()))
            .until(() -> rollerTurns() - startTurns[0] >= travelRollerTurns.get()))
        .andThen(backOffCommand()).finallyDo(motor::stopMotor).withName("Seat");
  }

  /**
   * Reverse the rollers, back off BackOffRollerTurns, and stop. The rollers can't reverse
   * instantly, so the back-off is counted from the moment they actually start turning backwards.
   */
  private Command backOffCommand() {
    double[] reverseStartTurns = new double[1];
    boolean[] reversed = new boolean[1];
    return runOnce(() -> reversed[0] = false).andThen(run(() -> {
      motor.setVoltage(backOffVolts.get());
      if (!reversed[0] && motor.getVelocity().getValueAsDouble() <= 0) {
        reversed[0] = true;
        reverseStartTurns[0] = rollerTurns();
      }
    }).until(() -> reversed[0] && reverseStartTurns[0] - rollerTurns() >= backOffRollerTurns.get()))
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
   * Hold-to-run, for a cone already held against the rollers: pull it in. If the current spikes
   * before the rollers have turned TravelRollerTurns, the cone is stuck, so eject it right away. If
   * the rollers get to TravelRollerTurns, the cone is at the end, so back off a hair and hold it
   * there, the same as tap A.
   */
  public Command intakeWithJamCheckCommand() {
    double[] startTurns = new double[1];
    double[] startSeconds = new double[1];
    int[] highReadings = new int[1];
    return runOnce(() -> {
      startTurns[0] = rollerTurns();
      startSeconds[0] = Timer.getFPGATimestamp();
      highReadings[0] = 0;
      jammed = false;
    }).andThen(run(() -> {
      motor.setVoltage(intakeVolts.get());
      boolean spinningUp = Timer.getFPGATimestamp() - startSeconds[0] < spinUpIgnoreSeconds.get();
      if (!spinningUp && statorCurrentAmps() > jamCurrentAmps.get()) {
        highReadings[0]++;
      } else {
        highReadings[0] = 0;
      }
      jammed = highReadings[0] >= jamLoops.get();
    }).until(() -> jammed || rollerTurns() - startTurns[0] >= travelRollerTurns.get()))
        .andThen(either(ejectCommand(), backOffCommand(), () -> jammed)).finallyDo(motor::stopMotor)
        .withName("IntakeJamCheck");
  }

  /** True from the moment a stuck cone is detected until the next time RT is pulled. */
  private boolean jammed = false;

  /** Motor current, amps (always positive). */
  private double statorCurrentAmps() {
    if (RobotBase.isSimulation()) {
      return Math.abs(motorSim.getCurrentDrawAmps()); // the pretend motor's current
    }
    return Math.abs(motor.getStatorCurrent().getValueAsDouble());
  }

  /** How many turns the rollers have made (positive = in). */
  private double rollerTurns() {
    return motor.getPosition().getValueAsDouble() / GEAR_RATIO;
  }

  @Override
  public void periodic() {
    double rollerRotations = rollerTurns();
    Command current = getCurrentCommand();
    Logger.recordOutput("EndEffector/Command", current == null ? "none" : current.getName());
    Logger.recordOutput("EndEffector/AppliedVolts", motor.getMotorVoltage().getValueAsDouble());
    Logger.recordOutput("EndEffector/StatorCurrentAmps", statorCurrentAmps());
    Logger.recordOutput("EndEffector/Jammed", jammed);
    Logger.recordOutput("EndEffector/MotorVelocityRPS", motor.getVelocity().getValueAsDouble());
    Logger.recordOutput("EndEffector/RollerRotations", rollerRotations);

    // Drawn at 1/10 speed, otherwise the spokes spin too fast to see which way they turn.
    for (int i = 0; i < spokes.length; i++) {
      spokes[i].setAngle(spokeDirection[i] * rollerRotations * 360.0 / 10.0);
    }
    Logger.recordOutput("EndEffector/Mechanism", mechanism);
  }

  // ---- 2D picture: side view, laid out like the real end effector. Sizes are in meters. ----
  // The cone comes in from the lower right, tip first, heading up and to the left. One roller sits
  // on the upper side of the cone and two on the lower side, and the two sides turn opposite ways.
  private static final double PICTURE_WIDTH = 0.66;
  private static final double PICTURE_HEIGHT = 0.72;
  /** Direction the cone travels when it is pulled in, degrees (0 = right, 90 = up). */
  private static final double IN_ANGLE_DEG = 122.6;
  /** Where the cone's tip first meets the rollers. */
  private static final double MOUTH_X = 0.36;
  private static final double MOUTH_Y = 0.36;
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
    }
    // j key (button 2) puts a crooked cone against the rollers
    if (DriverStation.isJoystickConnected(5) && DriverStation.getStickButtonPressed(5, 2)) {
      simPiece = CONE;
      simDepthInches = 0.0;
      simCrooked = true;
    }
    double turns = motorSim.getAngularPositionRotations();
    double deltaTurns = turns - simLastRollerTurns;
    simLastRollerTurns = turns;
    double endDepth = simPiece == CUBE ? SIM_CUBE_END_DEPTH_INCHES : SIM_CONE_END_DEPTH_INCHES;
    if (simPiece != NONE) {
      simDepthInches += deltaTurns * SIM_INCHES_PER_ROLLER_TURN;
      if (simDepthInches > endDepth) {
        simDepthInches = endDepth; // at the end: rollers slip, piece stays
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
    double depth = Units.inchesToMeters(simDepthInches);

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
