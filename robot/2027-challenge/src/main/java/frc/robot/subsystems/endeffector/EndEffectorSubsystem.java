package frc.robot.subsystems.endeffector;

import com.ctre.phoenix6.configs.TalonFXConfiguration;
import com.ctre.phoenix6.hardware.TalonFX;
import com.ctre.phoenix6.signals.NeutralModeValue;
import edu.wpi.first.math.system.plant.DCMotor;
import edu.wpi.first.math.system.plant.LinearSystemId;
import edu.wpi.first.wpilibj.simulation.DCMotorSim;
import edu.wpi.first.wpilibj.util.Color8Bit;
import edu.wpi.first.wpilibj2.command.Command;
import edu.wpi.first.wpilibj2.command.SubsystemBase;
import frc.robot.RobotMap;
import org.littletonrobotics.junction.Logger;
import org.littletonrobotics.junction.mechanism.LoggedMechanism2d;
import org.littletonrobotics.junction.mechanism.LoggedMechanismLigament2d;
import org.littletonrobotics.junction.networktables.LoggedNetworkNumber;

/** STEP 2 + 3: one motor, hold a button to spin the rollers in or out. Nothing else. */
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

  private final TalonFX motor = new TalonFX(RobotMap.END_EFFECTOR_MOTOR_CAN_ID);

  // ---- Live inputs on the dashboard: type a new value and it applies right away ----
  // They go back to the starting values above whenever the robot code restarts.
  private final LoggedNetworkNumber intakeVolts =
      new LoggedNetworkNumber("/SmartDashboard/EndEffector/IntakeVolts", INTAKE_VOLTS);
  private final LoggedNetworkNumber ejectVolts =
      new LoggedNetworkNumber("/SmartDashboard/EndEffector/EjectVolts", EJECT_VOLTS);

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
  }

  /** Hold-to-run: rollers pull the cone in while this command runs, stop when it ends. */
  public Command runInCommand() {
    return runEnd(() -> motor.setVoltage(intakeVolts.get()), motor::stopMotor).withName("RunIn");
  }

  /** Hold-to-run: rollers push the cone out while this command runs, stop when it ends. */
  public Command runOutCommand() {
    return runEnd(() -> motor.setVoltage(ejectVolts.get()), motor::stopMotor).withName("RunOut");
  }

  @Override
  public void periodic() {
    double rollerRotations = motor.getPosition().getValueAsDouble() / GEAR_RATIO;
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

  // ---- 2D picture (side view of the three rollers) ----
  private final LoggedMechanism2d mechanism = new LoggedMechanism2d(1.0, 1.0);
  private final LoggedMechanismLigament2d[] spokes = new LoggedMechanismLigament2d[3];

  private void buildMechanism2d() {
    double[][] centers = {{0.35, 0.70}, {0.50, 0.50}, {0.70, 0.25}}; // top, middle, bottom roller
    for (int i = 0; i < 3; i++) {
      spokes[i] = mechanism.getRoot("Roller" + i, centers[i][0], centers[i][1]).append(
          new LoggedMechanismLigament2d("Spoke" + i, 0.08, 0, 12, new Color8Bit(255, 255, 255)));
    }
  }

  // ---- Simulation only: a pretend motor so the rollers turn on a laptop ----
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
  }
}
