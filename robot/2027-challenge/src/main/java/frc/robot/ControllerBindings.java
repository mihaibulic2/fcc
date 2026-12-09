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

    // MEDIUM: tap A = pull cone to the end and hold it there, tap B = eject
    driver.a().onTrue(endEffector.seatCommand());
    driver.b().onTrue(endEffector.ejectCommand());

    // HARD: hold RT = pull in a cone that starts on the rollers, back it out if it jams.
    // Release RT = eject
    driver.rightTrigger().whileTrue(endEffector.intakeWithJamCheckCommand())
        .onFalse(endEffector.slowEjectCommand());

    // HARDEST: hold RB = rollers start once the cone's AprilTag says the cone is close, then pull
    // it to
    // the end. Release RB = eject, if the rollers ran
    driver.rightBumper().whileTrue(endEffector.intakeWhenTagCloseCommand())
        .onFalse(endEffector.ejectIfTagIntakeRanCommand());

    // Not a scoring mode: hold LT = measure the currents and the travel that RT needs
    driver.leftTrigger().whileTrue(endEffector.calibrateCommand());
  }

  public void setupOperatorBindings(CommandXboxController operator) {
    var container = RobotContainer.getInstance();
    if (container == null) {
      return; // nothing to bind before RobotContainer constructed
    }

    // Not used in this challenge: there is no second controller at the fixture.
  }
}
