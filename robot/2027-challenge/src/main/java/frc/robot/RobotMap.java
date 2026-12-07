package frc.robot;

/**
 * The RobotMap is a mapping from the ports sensors and actuators are wired into to a variable name.
 * This provides flexibility changing wiring.
 */
public final class RobotMap {

  public enum robotState {
    SIM, REAL, REPLAY;
  }

  public static robotState getRobotMode() {
    // return robotState.REPLAY;
    return Robot.isReal() ? robotState.REAL : robotState.SIM;
  }

  /**
   * CAN ID of the end effector motor. The end effector looks for its motor on the CAN bus when the
   * code starts, so this is only used if that search finds nothing.
   */
  public static final int END_EFFECTOR_MOTOR_CAN_ID = 1;

  /** Name of the Limelight, as set in its own settings page. */
  public static final String LIMELIGHT_NAME = "limelight";
}
