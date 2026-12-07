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

  private final TalonFX motor = new TalonFX(RobotMap.END_EFFECTOR_MOTOR_CAN_ID);

  // ---- Live inputs on the dashboard: type a new value and it applies right away ----
  // They go back to the starting values above whenever the robot code restarts.
  // The letter in front says which level first uses it: E = easy, M = medium, H = hard, H+ =
  // hardest.
  private final LoggedNetworkNumber intakeVolts = input("E IntakeVolts", INTAKE_VOLTS);
  private final LoggedNetworkNumber ejectVolts = input("E EjectVolts", EJECT_VOLTS);
  private final LoggedNetworkNumber travelRollerTurns =
      input("M TravelRollerTurns", TRAVEL_ROLLER_TURNS);
  private final LoggedNetworkNumber backOffRollerTurns =
      input("M BackOffRollerTurns", BACK_OFF_ROLLER_TURNS);
  private final LoggedNetworkNumber backOffVolts = input("M BackOffVolts", BACK_OFF_VOLTS);
  private final LoggedNetworkNumber ejectSeconds = input("M EjectSeconds", EJECT_SECONDS);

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
    boolean[] reversed = new boolean[1];
    return runOnce(() -> startTurns[0] = rollerTurns())
        .andThen(run(() -> motor.setVoltage(intakeVolts.get()))
            .until(() -> rollerTurns() - startTurns[0] >= travelRollerTurns.get()))
        .andThen(runOnce(() -> reversed[0] = false)).andThen(run(() -> {
          motor.setVoltage(backOffVolts.get());
          if (!reversed[0] && motor.getVelocity().getValueAsDouble() <= 0) {
            reversed[0] = true;
            startTurns[0] = rollerTurns();
          }
        }).until(() -> reversed[0] && startTurns[0] - rollerTurns() >= backOffRollerTurns.get()))
        .finallyDo(motor::stopMotor).withName("Seat");
  }

  /** Tap-to-run: rollers run out for EjectSeconds, then stop. */
  public Command ejectCommand() {
    double[] startSeconds = new double[1];
    return runOnce(() -> startSeconds[0] = Timer.getFPGATimestamp())
        .andThen(run(() -> motor.setVoltage(ejectVolts.get()))
            .until(() -> Timer.getFPGATimestamp() - startSeconds[0] >= ejectSeconds.get()))
        .finallyDo(motor::stopMotor).withName("Eject");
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
    Logger.recordOutput("EndEffector/StatorCurrentAmps",
        motor.getStatorCurrent().getValueAsDouble());
    Logger.recordOutput("EndEffector/MotorVelocityRPS", motor.getVelocity().getValueAsDouble());
    Logger.recordOutput("EndEffector/RollerRotations", rollerRotations);

    // Drawn at 1/10 speed, otherwise the spokes spin too fast to see which way they turn.
    for (LoggedMechanismLigament2d spoke : spokes) {
      spoke.setAngle(rollerRotations * 360.0 / 10.0);
    }
    Logger.recordOutput("EndEffector/Mechanism", mechanism);
  }

  // ---- 2D picture: side view, cone comes in from the right. Sizes are in meters. ----
  private static final double PICTURE_WIDTH = 0.80;
  private static final double PICTURE_HEIGHT = 0.40;
  private static final double PICTURE_MID_Y = PICTURE_HEIGHT / 2;
  /** Where the cone meets the rollers. */
  private static final double PICTURE_MOUTH_X = 0.42;
  private static final double ROLLER_RADIUS = Units.inchesToMeters(1.0);

  private final LoggedMechanism2d mechanism = new LoggedMechanism2d(PICTURE_WIDTH, PICTURE_HEIGHT);
  private final LoggedMechanismLigament2d[] spokes = new LoggedMechanismLigament2d[3];

  private void buildMechanism2d() {
    double gap = 0.09; // roller centers sit this far above and below the cone's path
    double[][] centers = {{PICTURE_MOUTH_X, PICTURE_MID_Y + gap}, // top roller
        {PICTURE_MOUTH_X, PICTURE_MID_Y - gap}, // bottom roller
        {PICTURE_MOUTH_X - 0.12, PICTURE_MID_Y + gap} // rear roller
    };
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

  // ---- Simulation only: a pretend motor and a pretend cone, so this runs on a laptop ----
  // None of this runs on the real robot.
  /** How far the cone goes in before it hits the end, inches. */
  private static final double SIM_END_DEPTH_INCHES = 12.8125; // one cone height
  /** Roller is 2 in across, so one roller turn moves the cone this many inches. */
  private static final double SIM_INCHES_PER_ROLLER_TURN = 2.0 * Math.PI;

  private boolean simConePresent = false;
  private double simConeDepthInches = 0.0; // 0 = just touching the rollers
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
    mechanism.getRoot("End", PICTURE_MOUTH_X - CONE_LENGTH, PICTURE_MID_Y - 0.10)
        .append(new LoggedMechanismLigament2d("EndLine", 0.20, 90, 4, new Color8Bit(230, 40, 40)));
    // orange outline = the cone, drawn only when one is present (lengths are 0 until then)
    Color8Bit orange = new Color8Bit(255, 150, 20);
    simConeRoot = mechanism.getRoot("Cone", PICTURE_MOUTH_X, PICTURE_MID_Y + CONE_TIP_HALF);
    simConePieces[0] = simConeRoot.append(new LoggedMechanismLigament2d("Tip", 0, -90, 5, orange));
    simConePieces[1] = simConePieces[0]
        .append(new LoggedMechanismLigament2d("Bottom", 0, 90 - CONE_SLOPE_DEG, 5, orange));
    simConePieces[2] = simConePieces[1]
        .append(new LoggedMechanismLigament2d("Base", 0, 90 + CONE_SLOPE_DEG, 5, orange));
    simConePieces[3] = simConePieces[2]
        .append(new LoggedMechanismLigament2d("Top", 0, 90 + CONE_SLOPE_DEG, 5, orange));
    simFootRoot = mechanism.getRoot("ConeFoot", PICTURE_MOUTH_X, PICTURE_MID_Y - CONE_FOOT_HALF);
    simConePieces[4] = simFootRoot.append(new LoggedMechanismLigament2d("Foot", 0, 90, 8, orange));
  }

  private void updateSimCone() {
    // 'c' key (keyboard joystick on slot 5, button 1) puts a cone against the rollers
    if (DriverStation.isJoystickConnected(5) && DriverStation.getStickButtonPressed(5, 1)) {
      simConePresent = true;
      simConeDepthInches = 0.0;
    }
    double turns = motorSim.getAngularPositionRotations();
    double deltaTurns = turns - simLastRollerTurns;
    simLastRollerTurns = turns;
    if (simConePresent) {
      simConeDepthInches += deltaTurns * SIM_INCHES_PER_ROLLER_TURN;
      if (simConeDepthInches > SIM_END_DEPTH_INCHES) {
        simConeDepthInches = SIM_END_DEPTH_INCHES; // at the end: rollers slip, cone stays
      }
      if (simConeDepthInches < -0.5) {
        simConePresent = false; // pushed back out past the rollers: gone
      }
    }
    double tipX = PICTURE_MOUTH_X - Units.inchesToMeters(simConeDepthInches);
    simConeRoot.setPosition(tipX, PICTURE_MID_Y + CONE_TIP_HALF);
    simFootRoot.setPosition(tipX + CONE_LENGTH, PICTURE_MID_Y - CONE_FOOT_HALF);
    for (int i = 0; i < simConePieces.length; i++) {
      simConePieces[i].setLength(simConePresent ? CONE_PIECE_LENGTHS[i] : 0.0);
    }
    Logger.recordOutput("EndEffector/Sim/ConePresent", simConePresent);
    Logger.recordOutput("EndEffector/Sim/ConeGapToEndInches",
        simConePresent ? SIM_END_DEPTH_INCHES - simConeDepthInches : -1.0);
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
    updateSimCone();
  }
}
