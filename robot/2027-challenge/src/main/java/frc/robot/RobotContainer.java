// Copyright (c) FIRST and other WPILib contributors.
// Open Source Software; you can modify and/or share it under the terms of
// the WPILib BSD license file in the root directory of this project.
package frc.robot;

import edu.wpi.first.wpilibj2.command.button.CommandXboxController;
import frc.robot.subsystems.endeffector.EndEffectorSubsystem;

public class RobotContainer extends ControllerBindings {
  private static RobotContainer instance;

  private final CommandXboxController controller = new CommandXboxController(0);
  private final CommandXboxController operaterController = new CommandXboxController(1);

  private final EndEffectorSubsystem endEffector = new EndEffectorSubsystem();

  public static RobotContainer getInstance() {
    return instance;
  }

  public EndEffectorSubsystem getEndEffector() {
    return endEffector;
  }

  public CommandXboxController getDriverController() {
    return controller;
  }

  public CommandXboxController getOperatorController() {
    return operaterController;
  }

  public RobotContainer() {
    instance = this;

    setupDriveBindings(controller);
    setupOperatorBindings(operaterController);
  }
}
