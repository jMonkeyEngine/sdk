/*
 *  Copyright (c) 2009-2010 jMonkeyEngine
 *  All rights reserved.
 * 
 *  Redistribution and use in source and binary forms, with or without
 *  modification, are permitted provided that the following conditions are
 *  met:
 * 
 *  * Redistributions of source code must retain the above copyright
 *    notice, this list of conditions and the following disclaimer.
 * 
 *  * Redistributions in binary form must reproduce the above copyright
 *    notice, this list of conditions and the following disclaimer in the
 *    documentation and/or other materials provided with the distribution.
 * 
 *  * Neither the name of 'jMonkeyEngine' nor the names of its contributors
 *    may be used to endorse or promote products derived from this software
 *    without specific prior written permission.
 * 
 *  THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
 *  "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED
 *  TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR
 *  PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR
 *  CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL,
 *  EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO,
 *  PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR
 *  PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF
 *  LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING
 *  NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 *  SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package com.jme3.gde.vehiclecreator;

import com.jayfella.jme.vehicle.Vehicle;
import com.jme3.gde.core.scene.SceneApplication;
import com.jme3.gde.core.scene.controller.AbstractCameraController;
import com.jme3.input.ChaseCamera;
import com.jme3.input.InputManager;
import com.jme3.input.event.KeyInputEvent;
import com.jme3.math.FastMath;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.scene.CameraNode;
import com.jme3.scene.Node;
import com.jme3.scene.Spatial;
import com.jme3.scene.control.CameraControl;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Camera controller of the vehicle creator's preview. Provides the orbit
 * camera the scene viewer usually offers, plus two modes that follow the
 * edited Vehicle: jME's chase camera, and a first-person camera fixed to
 * the vehicle's dash-cam location (see
 * {@link Vehicle#locateDashCam(com.jme3.math.Vector3f)}).
 *
 * @author normenhansen
 */
public class VehicleCreatorCameraController extends AbstractCameraController {

    private static final Logger logger = Logger.getLogger(VehicleCreatorCameraController.class.getName());
    /**
     * a 180-degree yaw rotation; jME cameras look along their own -Z axis,
     * while the vehicles' forward is +Z, so a camera node must be flipped
     * to look forward
     */
    private static final Quaternion flipYaw
            = new Quaternion().fromAngleAxis(0, Vector3f.UNIT_Y);
    /**
     * near-plane distance used by the first-person camera, so that the
     * dashboard and windshield are not clipped
     */
    private static final float dashCamNear = 0.1f;

    private Spatial vehicle;
    private VehicleEditorController editorController;
    private volatile CameraMode mode = CameraMode.ORBIT;
    /**
     * the chase camera, while chase mode is active, otherwise null
     */
    private ChaseCamera chaseCam;
    /**
     * the vehicle node the chase camera control was added to
     */
    private Node chaseNode;
    /**
     * the camera node used as the first-person camera, while that mode is
     * active, otherwise null
     */
    private CameraNode dashCamNode;
    /**
     * vertical field of view (in radians) saved when entering first-person
     * mode, to restore when leaving it
     */
    private float savedFovY;
    /**
     * near-plane distance saved when entering first-person mode
     */
    private float savedNear;
    /**
     * scratch vector, only used on the render thread
     */
    private final Vector3f tmpVector = new Vector3f();

    public VehicleCreatorCameraController(Camera cam, InputManager inputManager) {
        super(cam, inputManager);
    }

    @Override
    public void update(float f) {
        super.update(f);
        // the chase and first-person cameras position the preview camera
        // from their scene-graph controls; only the orbit camera tracks its
        // focus here
        if (mode == CameraMode.ORBIT && vehicle != null) {
            doSetCamFocus(vehicle.getWorldTranslation());
        }
    }

    @Override
    public void onAnalog(String name, float value, float tpf) {
        // in the other modes the camera is driven by its own controls, and
        // the orbit camera's mouse bindings must not interfere with them
        if (mode != CameraMode.ORBIT) {
            return;
        }
        super.onAnalog(name, value, tpf);
    }

    @Override
    protected void checkClick(int button, boolean pressed) {
    }

    /**
     * @param vehicle the vehicle to set
     */
    public void setVehicle(Spatial vehicle) {
        this.vehicle = vehicle;
    }

    /**
     * @param editorController the controller to forward test-drive keys to
     */
    public void setEditorController(VehicleEditorController editorController) {
        this.editorController = editorController;
    }

    /**
     * The scene viewer forwards keyboard events to the active camera
     * controller only, bypassing jME's InputManager, so the driving keys
     * are handed to the vehicle editor here.
     */
    @Override
    public void onKeyEvent(KeyInputEvent kie) {
        super.onKeyEvent(kie);
        if (editorController != null) {
            editorController.forwardJmeTestKey(kie.getKeyCode(), kie.isPressed());
        }
    }

    @Override
    public boolean useCameraControls() {
        return true;
    }

    /**
     * Switch to another camera mode. Can be called from any thread; the
     * switch itself happens on the render thread.
     *
     * @param newMode the camera mode to activate
     */
    public void setMode(CameraMode newMode) {
        SceneApplication.getApplication().enqueue(() -> {
            doSetMode(newMode);
            return null;
        });
    }

    /**
     * @return the currently active camera mode
     */
    public CameraMode getMode() {
        return mode;
    }

    /**
     * Activate the given camera mode, running on the render thread. Only
     * the orbit camera works without a Vehicle; the other modes need the
     * vehicle to follow.
     */
    private void doSetMode(CameraMode newMode) {
        if (newMode == mode) {
            return;
        }
        Vehicle mavVehicle = (editorController == null) ? null : editorController.getVehicle();
        if (newMode != CameraMode.ORBIT && (mavVehicle == null || mavVehicle.getNode() == null)) {
            logger.log(Level.WARNING, "Cannot switch to the {0} camera without a Vehicle.", newMode);
            return;
        }
        detachCameraExtras();
        mode = newMode;
        switch (mode) {
            case CHASE:
                enableChaseCamera(mavVehicle);
                break;
            case FIRST_PERSON:
                enableDashCamera(mavVehicle);
                break;
            default:
                break;
        }
    }

    /**
     * Attach jME's chase camera to the vehicle node, so that the camera
     * follows the vehicle during a test drive. Drag with the mouse to
     * rotate the camera around the vehicle, use the mouse wheel to zoom;
     * the camera trails back behind the vehicle while it drives.
     */
    private void enableChaseCamera(Vehicle mavVehicle) {
        Node vehicleNode = mavVehicle.getNode();
        // the constructor adds the chase camera as a control to the
        // vehicle node (which makes it follow the vehicle) and registers
        // its mouse mappings with the input manager
        chaseCam = new ChaseCamera(cam, vehicleNode, inputManager);
        chaseCam.setSmoothMotion(true);
        chaseCam.setMinDistance(2f);
        chaseCam.setMaxDistance(20f);
        chaseCam.setDefaultDistance(6f);
        // the preview canvas is embedded in the SDK's window; leave the
        // mouse cursor alone while rotating
        chaseCam.setHideCursorOnRotate(false);
        // the chase camera orbits its target in world space, so derive its
        // start angle from the vehicle's forward direction to start out
        // behind the vehicle rather than beside it
        Vector3f forward = vehicleNode.getWorldRotation().mult(Vector3f.UNIT_Z, tmpVector);
        chaseCam.setDefaultHorizontalRotation(FastMath.atan2(-forward.z, -forward.x));
        chaseNode = vehicleNode;
    }

    /**
     * Attach a camera node to the vehicle node, at the vehicle's dash-cam
     * location and looking along the vehicle's forward direction, for a
     * first-person view from the driver's seat. The camera keeps the
     * vehicle's orientation, including its roll and pitch.
     */
    private void enableDashCamera(Vehicle mavVehicle) {
        Node vehicleNode = mavVehicle.getNode();
        dashCamNode = new CameraNode("VehicleDashCam", cam);
        dashCamNode.setControlDir(CameraControl.ControlDirection.SpatialToCamera);
        mavVehicle.locateDashCam(tmpVector);
        dashCamNode.setLocalTranslation(tmpVector);
        dashCamNode.setLocalRotation(flipYaw);
        dashCamNode.setEnabled(true);
        vehicleNode.attachChild(dashCamNode);
        // the preview camera's near plane would clip the dashboard and the
        // windshield; remember the current settings to restore them when
        // leaving first-person mode
        savedFovY = 2f * FastMath.atan(cam.getFrustumTop() / cam.getFrustumNear());
        savedNear = cam.getFrustumNear();
        applyFrustum(dashCamNear);
    }

    /**
     * Remove the chase camera control and the first-person camera node, if
     * attached, and restore the preview camera's near plane.
     */
    private void detachCameraExtras() {
        if (chaseCam != null) {
            chaseNode.removeControl(chaseCam);
            chaseCam.cleanupWithInput(inputManager);
            chaseCam = null;
            chaseNode = null;
        }
        if (dashCamNode != null) {
            dashCamNode.removeFromParent();
            dashCamNode.setEnabled(false);
            dashCamNode = null;
            applyFrustum(savedNear);
        }
    }

    /**
     * Apply a near-plane distance to the preview camera, preserving its
     * field of view and aspect ratio.
     */
    private void applyFrustum(float near) {
        float aspect = (float) cam.getWidth() / cam.getHeight();
        cam.setFrustumPerspective(savedFovY * FastMath.RAD_TO_DEG, aspect,
                near, cam.getFrustumFar());
    }

    /**
     * Detach the chase camera control and the first-person camera node
     * when the scene closes, so that the chase camera's input mappings and
     * the dash camera node do not outlive the editor.
     */
    @Override
    public void disable() {
        SceneApplication.getApplication().enqueue(() -> {
            detachCameraExtras();
            return null;
        });
        super.disable();
    }
}
