package frc.robot;

import edu.wpi.first.wpilibj2.command.button.CommandXboxController;

/**
 * Helper that wires controller buttons to subsystem commands. Dependencies (controllers and
 * subsystems) are obtained from RobotContainer getters so both classes share the same subsystem
 * instances.
 */
public class ControllerBindings {

  public void setupDriveBindings(CommandXboxController driver) {
    var container = RobotContainer.getInstance();
    if (container == null) {
      return; // nothing to bind before RobotContainer constructed
    }

    var endEffector = container.getEndEffector();

    // EASY: hold X = cone in, hold Y = cone out
    driver.x().whileTrue(endEffector.runInCommand());
    driver.y().whileTrue(endEffector.runOutCommand());

    // MEDIUM: tap A = pull cone to the end and back off a hair, tap B = eject
    driver.a().onTrue(endEffector.seatCommand());
    driver.b().onTrue(endEffector.ejectCommand());

    // HARD: hold RT = pull cone in, back it out if it is stuck. Release RT = eject
    driver.rightTrigger().whileTrue(endEffector.intakeWithJamCheckCommand())
        .onFalse(endEffector.ejectCommand());
  }

  public void setupOperatorBindings(CommandXboxController operator) {
    var container = RobotContainer.getInstance();
    if (container == null) {
      return; // nothing to bind before RobotContainer constructed
    }

    // Not used in this challenge: there is no second controller at the fixture.
  }
}
