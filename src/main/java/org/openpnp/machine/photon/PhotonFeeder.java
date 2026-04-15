package org.openpnp.machine.photon;

import org.openpnp.ConfigurationListener;
import org.openpnp.gui.support.Wizard;
import org.openpnp.machine.photon.exceptions.FeedFailureException;
import org.openpnp.machine.photon.exceptions.FeederHasNoLocationOffsetException;
import org.openpnp.machine.photon.exceptions.NoSlotAddressException;
import org.openpnp.machine.photon.exceptions.UnconfiguredSlotException;
import org.openpnp.machine.photon.protocol.ErrorTypes;
import org.openpnp.machine.photon.protocol.PhotonBus;
import org.openpnp.machine.photon.protocol.PhotonBusInterface;
import org.openpnp.machine.photon.protocol.commands.*;
import org.openpnp.machine.photon.sheets.FeederPropertySheet;
import org.openpnp.machine.photon.sheets.GlobalConfigPropertySheet;
import org.openpnp.machine.reference.ReferenceActuator;
import org.openpnp.machine.reference.ReferenceFeeder;
import org.openpnp.machine.reference.driver.GcodeDriver;
import org.openpnp.model.Configuration;
import org.openpnp.model.Length;
import org.openpnp.model.LengthUnit;
import org.openpnp.model.Location;
import org.openpnp.model.Solutions;
import org.openpnp.spi.*;
import org.openpnp.util.FeederVisionHelper;
import org.openpnp.util.FeederVisionHelper.FeederVisionHelperParams;
import org.openpnp.util.FeederVisionHelper.FindFeaturesMode;
import org.openpnp.util.FeederVisionHelper.PipelineType;
import org.openpnp.util.MovableUtils;
import org.openpnp.vision.pipeline.CvPipeline;
import org.pmw.tinylog.Logger;
import org.simpleframework.xml.Attribute;
import org.simpleframework.xml.Element;

import javax.swing.*;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PhotonFeeder extends ReferenceFeeder {
    public static final String ACTUATOR_DATA_NAME = "PhotonFeederData";
    PhotonProperties photonProperties;

    @Attribute(required = false)
    protected String hardwareId;

    protected Integer slotAddress = null;

    @Attribute(required = false)
    protected int partPitch = 4;

    protected boolean initialized = false;

    @Element(required = false)
    private Location offset;

    private static PhotonBusInterface photonBus;

    @Attribute(required = false)
    protected boolean moveWhileFeeding = true;

    // Vision fields
    public enum CalibrationTrigger {
        None,
        OnFirstUse,
        UntilConfident,
        OnEachTapeFeed
    }

    @Attribute(required = false)
    protected CalibrationTrigger calibrationTrigger = CalibrationTrigger.None;

    @Element(required = false)
    private CvPipeline pipeline = FeederVisionHelper.createDefaultPipeline(PipelineType.CircularSymmetry);

    @Attribute(required = false)
    protected PipelineType pipelineType = PipelineType.CircularSymmetry;

    @Element(required = false)
    protected Location hole1Location = new Location(LengthUnit.Millimeters);

    @Element(required = false)
    protected Location hole2Location = new Location(LengthUnit.Millimeters);

    @Element(required = false)
    private Length feedPitch = new Length(4, LengthUnit.Millimeters);

    @Attribute(required = false)
    protected boolean normalizePickLocation = true;

    @Attribute(required = false)
    protected boolean snapToAxis = false;

    @Element(required = false)
    private Length precisionWanted = new Length(0.1, LengthUnit.Millimeters);

    @Attribute(required = false)
    private int calibrationCount = 0;

    @Element(required = false)
    private Length sumOfErrors = new Length(0, LengthUnit.Millimeters);

    @Element(required = false)
    private Length sumOfErrorSquares = new Length(0, LengthUnit.Millimeters);

    @Attribute(required = false)
    protected double calibrationToleranceMm = 1.95;

    @Attribute(required = false)
    protected double sprocketHoleToleranceMm = 0.6;

    @Attribute(required = false)
    protected int calibrateMaxPasses = 3;

    @Attribute(required = false)
    protected double calibrateToleranceMm = 0.3;

    @Attribute(required = false)
    protected int calibrateMinStatistic = 2;

    // EIA 481 standard constants
    static final double sprocketHoleDiameterMm = 1.5;
    static final double sprocketHolePitchMm = 4;

    // Transient vision state (not persisted, reset on unhome)
    protected Location visionOffset;

    public PhotonFeeder() {
        Configuration.get().addListener(new ConfigurationListener.Adapter() {
            @Override
            public void configurationLoaded(Configuration configuration) {
                photonProperties = new PhotonProperties(configuration.getMachine());

                // Ensure actuators are added to the machine when it has PhotonFeeders
                getDataActuator();
                populatePhotonBus();
            }

            @Override
            public void configurationComplete(Configuration configuration) throws Exception {
                Configuration.get().getMachine().addListener(new MachineListener.Adapter() {
                    @Override
                    public void machineHeadActivity(Machine machine, Head head) {
                        checkHomedState(machine);
                    }

                    @Override
                    public void machineEnabled(Machine machine) {
                        checkHomedState(machine);
                    }
                });
            }
        });
    }

    public static void setBus(PhotonBusInterface bus) {
        photonBus = bus;
    }

    public static PhotonBusInterface getBus() {
        populatePhotonBus();
        return photonBus;
    }

    private static void populatePhotonBus() {
        if (photonBus != null) {
            return;
        }

        photonBus = new PhotonBus(0, getDataActuator());
    }

    @Override
    public Location getPickLocation() throws Exception {
        verifyFeederLocationIsFullyConfigured();

        if (isVisionEnabled() && visionOffset != null) {
            return FeederVisionHelper.getPartLocation(1, visionOffset,
                    getVisionHelperParams(null, null), 0.0);
        }
        return offset.offsetWithRotationFrom(getSlot().getLocation());
    }

    private void verifyFeederLocationIsFullyConfigured() throws NoSlotAddressException,
            UnconfiguredSlotException, FeederHasNoLocationOffsetException {
        if (slotAddress == null) {
            throw new NoSlotAddressException(
                    String.format("Photon Feeder with address %s has no address. Is it inserted?", hardwareId)
            );
        }

        if (getSlot().getLocation() == null) {
            throw new UnconfiguredSlotException(
                    String.format("The slot at address %s has no location configured.", slotAddress)
            );
        }

        if (offset == null) {
            throw new FeederHasNoLocationOffsetException(
                    String.format("Photon Feeder with address %s has no location offset.", hardwareId)
            );
        }
    }

    public void setOffset(Location offsets) {
        Object oldValue = this.offset;
        this.offset = offsets;
        firePropertyChange("offsets", oldValue, offsets);
    }

    public Location getOffset() {
        return offset;
    }

    public boolean getMoveWhileFeeding() {
        return moveWhileFeeding;
    }

    public void setMoveWhileFeeding(boolean moveWhileFeeding) {
        this.moveWhileFeeding = moveWhileFeeding;
    }

    // Vision methods

    public Location getBasePickLocation() throws Exception {
        verifyFeederLocationIsFullyConfigured();
        return offset.offsetWithRotationFrom(getSlot().getLocation());
    }

    public void checkHomedState(Machine machine) {
        if (!machine.isHomed()) {
            resetCalibration();
        }
    }

    public boolean isVisionEnabled() {
        return calibrationTrigger != CalibrationTrigger.None;
    }

    public Camera getCamera() throws Exception {
        return Configuration.get()
                .getMachine()
                .getDefaultHead()
                .getDefaultCamera();
    }

    private FeederVisionHelperParams getVisionHelperParams(Camera camera, CvPipeline pipeline) {
        Location partLocation;
        try {
            partLocation = getBasePickLocation();
        } catch (Exception e) {
            partLocation = new Location(LengthUnit.Millimeters);
        }
        return new FeederVisionHelperParams(camera, pipelineType, pipeline, 2000,
                normalizePickLocation, snapToAxis,
                new Length(partPitch, LengthUnit.Millimeters), feedPitch, 1,
                partLocation, hole1Location, hole2Location,
                calibrationToleranceMm, sprocketHoleToleranceMm);
    }

    public CvPipeline getCvPipeline(Camera camera, boolean clone, boolean autoSetup) {
        try {
            CvPipeline cvPipeline = getPipeline();
            if (clone) {
                cvPipeline = cvPipeline.clone();
            }
            cvPipeline.setProperty("camera", camera);
            cvPipeline.setProperty("feeder", this);
            cvPipeline.setProperty("sprocketHole.diameter",
                    new Length(sprocketHoleDiameterMm, LengthUnit.Millimeters));
            Length range;
            if (autoSetup) {
                Location upp = camera.getUnitsPerPixelAtZ();
                range = camera.getWidth() > camera.getHeight()
                        ? upp.getLengthX().multiply(camera.getHeight())
                        : upp.getLengthY().multiply(camera.getWidth());
            } else {
                range = getHole1Location().getLinearLengthTo(getHole2Location())
                        .multiply(0.5)
                        .add(new Length(sprocketHolePitchMm, LengthUnit.Millimeters));
            }
            cvPipeline.setProperty("sprocketHole.maxDistance", range);
            return cvPipeline;
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    public void ensureCameraZ(Camera camera, boolean setZ) throws Exception {
        Location partLocation = getBasePickLocation();
        if (camera.isUnitsPerPixelAtZCalibrated()
                && !partLocation.getLengthZ().isInitialized()) {
            throw new Exception("Feeder " + getName()
                    + ": Please set the pick location Z coordinate first, "
                    + "it is required to determine the true scale of the camera view.");
        }
        if (setZ && partLocation.getLengthZ().isInitialized()) {
            camera.moveTo(camera.getLocation().deriveLengths(
                    null, null, partLocation.getLengthZ(), null));
        }
    }

    public void assertCalibrated(boolean tapeFeed) throws Exception {
        if (calibrationTrigger == CalibrationTrigger.None) {
            return;
        }
        if (getHole1Location().convertToUnits(LengthUnit.Millimeters)
                .getLinearDistanceTo(getHole2Location()) < 3) {
            throw new Exception("Feeder " + getName()
                    + " sprocket hole locations undefined/too close together.");
        }
        if ((visionOffset == null && calibrationTrigger != CalibrationTrigger.None)
                || (tapeFeed && calibrationTrigger == CalibrationTrigger.UntilConfident
                        && !isPrecisionSufficient())
                || (tapeFeed && calibrationTrigger == CalibrationTrigger.OnEachTapeFeed)) {
            obtainCalibratedVisionOffset();
            if (visionOffset == null) {
                throw new Exception(String.format("Vision failed on feeder %s.", getName()));
            }
        }
    }

    protected void obtainCalibratedVisionOffset() throws Exception {
        Camera camera = getCamera();
        try (CvPipeline cvPipeline = getCvPipeline(camera, true, false)) {
            performVisionOperations(camera, cvPipeline, false, false, true);
        }
    }

    public void performSprocketCalibration() throws Exception {
        Camera camera = getCamera();
        try (CvPipeline cvPipeline = getCvPipeline(camera, true, false)) {
            performVisionOperations(camera, cvPipeline, false, false, true);
        }
    }

    protected void performVisionOperations(Camera camera, CvPipeline cvPipeline,
            boolean storeHoles, boolean storePickLocation, boolean storeVisionOffset)
            throws Exception {
        Location runningHole1Location = getHole1Location();
        Location runningHole2Location = getHole2Location();
        Location runningPickLocation = getBasePickLocation();
        Location runningVisionOffset = getVisionOffset();
        ensureCameraZ(camera, true);

        if (storeHoles || storePickLocation || storeVisionOffset) {
            for (int i = 0; i < calibrateMaxPasses; i++) {
                Location midPoint = runningHole1Location.add(runningHole2Location)
                        .multiply(0.5, 0.5, 0, 0)
                        .derive(camera.getLocation(), false, false, true, false)
                        .derive(null, null, null,
                                runningPickLocation.getRotation());
                Logger.debug("calibrating sprocket holes pass {} midPoint is {}", i, midPoint);
                MovableUtils.moveToLocationAtSafeZ(camera, midPoint);
                FeederVisionHelper feature = new FeederVisionHelper(
                        getVisionHelperParams(camera, cvPipeline))
                        .findFeatures(FindFeaturesMode.CalibrateHoles);
                runningHole1Location = feature.getCalibratedHole1Location();
                runningHole2Location = feature.getCalibratedHole2Location();
                runningPickLocation = feature.getCalibratedPickLocation();

                Location uncalibratedPick1Location = FeederVisionHelper.getPartLocation(
                        1, runningVisionOffset, getVisionHelperParams(null, null), 0.0);
                Location calibratedPick1Location = FeederVisionHelper.getPartLocation(
                        1, feature.getCalibratedVisionOffset(),
                        getVisionHelperParams(null, null), 0.0);
                Length error = calibratedPick1Location
                        .getLinearLengthTo(uncalibratedPick1Location);
                Logger.trace("new vision offset {} vs. previous {} error {}",
                        feature.getCalibratedVisionOffset(), runningVisionOffset, error);

                if (storeHoles) {
                    setHole1Location(runningHole1Location);
                    setHole2Location(runningHole2Location);
                }
                if (storePickLocation) {
                    setOffset(runningPickLocation);
                }
                if (storeVisionOffset) {
                    if (visionOffset != null) {
                        addCalibrationError(error);
                    }
                    setVisionOffset(feature.getCalibratedVisionOffset());
                }
                if (error.convertToUnits(LengthUnit.Millimeters).getValue()
                        < calibrateToleranceMm) {
                    break;
                }
                runningVisionOffset = feature.getCalibratedVisionOffset();
            }
        }
    }

    public void showFeatures() throws Exception {
        Camera camera = getCamera();
        ensureCameraZ(camera, true);
        camera.moveTo(getBasePickLocation());
        try (CvPipeline cvPipeline = getCvPipeline(camera, true, true)) {
            FeederVisionHelper tape = new FeederVisionHelper(
                    getVisionHelperParams(camera, cvPipeline));
            tape.findFeatures(null);
        }
    }

    public void autoSetup() throws Exception {
        Camera camera = getCamera();
        if (calibrationTrigger == CalibrationTrigger.None) {
            setCalibrationTrigger(CalibrationTrigger.UntilConfident);
        }
        ensureCameraZ(camera, true);
        Exception e = autoSetupPipeline(camera, pipelineType);
        if (e != null) {
            Logger.debug(e, "Auto-Setup: final exception");
            throw e;
        }
    }

    protected Exception autoSetupPipeline(Camera camera, PipelineType type) {
        try (CvPipeline cvPipeline = getCvPipeline(camera, true, true)) {
            FeederVisionHelper feature = new FeederVisionHelper(
                    getVisionHelperParams(camera, cvPipeline))
                    .findFeatures(FindFeaturesMode.FromPickLocationGetHoles);
            // Store the detected hole locations
            setHole1Location(feature.getCalibratedHole1Location());
            setHole2Location(feature.getCalibratedHole2Location());
            resetCalibrationStatistics();
            try {
                performVisionOperations(camera, cvPipeline, true, false, true);
            } finally {
                MovableUtils.moveToLocationAtSafeZ(camera, getBasePickLocation());
                MovableUtils.fireTargetedUserAction(camera);
            }
            return null;
        } catch (Exception e) {
            return e;
        }
    }

    @Override
    public Location getJobPreparationLocation() {
        if (isVisionEnabled() && visionOffset == null) {
            try {
                return getBasePickLocation();
            } catch (Exception e) {
                return null;
            }
        }
        return null;
    }

    // Vision getters/setters

    public CalibrationTrigger getCalibrationTrigger() {
        return calibrationTrigger;
    }

    public void setCalibrationTrigger(CalibrationTrigger calibrationTrigger) {
        Object oldValue = this.calibrationTrigger;
        this.calibrationTrigger = calibrationTrigger;
        firePropertyChange("calibrationTrigger", oldValue, calibrationTrigger);
    }

    public CvPipeline getPipeline() {
        return pipeline;
    }

    public void setPipeline(CvPipeline pipeline) {
        this.pipeline = pipeline;
    }

    public PipelineType getPipelineType() {
        return pipelineType;
    }

    public void setPipelineType(PipelineType pipelineType) {
        Object oldValue = this.pipelineType;
        this.pipelineType = pipelineType;
        firePropertyChange("pipelineType", oldValue, pipelineType);
    }

    public void resetPipeline(PipelineType type) {
        pipeline = FeederVisionHelper.createDefaultPipeline(type);
        setPipelineType(type);
    }

    public Location getHole1Location() {
        return hole1Location;
    }

    public void setHole1Location(Location hole1Location) {
        Object oldValue = this.hole1Location;
        this.hole1Location = hole1Location;
        firePropertyChange("hole1Location", oldValue, hole1Location);
        resetCalibration();
    }

    public Location getHole2Location() {
        return hole2Location;
    }

    public void setHole2Location(Location hole2Location) {
        Object oldValue = this.hole2Location;
        this.hole2Location = hole2Location;
        firePropertyChange("hole2Location", oldValue, hole2Location);
        resetCalibration();
    }

    public Length getFeedPitch() {
        return feedPitch;
    }

    public void setFeedPitch(Length feedPitch) {
        Object oldValue = this.feedPitch;
        this.feedPitch = feedPitch;
        firePropertyChange("feedPitch", oldValue, feedPitch);
    }

    public boolean isNormalizePickLocation() {
        return normalizePickLocation;
    }

    public void setNormalizePickLocation(boolean normalizePickLocation) {
        Object oldValue = this.normalizePickLocation;
        this.normalizePickLocation = normalizePickLocation;
        firePropertyChange("normalizePickLocation", oldValue, normalizePickLocation);
    }

    public boolean isSnapToAxis() {
        return snapToAxis;
    }

    public void setSnapToAxis(boolean snapToAxis) {
        Object oldValue = this.snapToAxis;
        this.snapToAxis = snapToAxis;
        firePropertyChange("snapToAxis", oldValue, snapToAxis);
    }

    public Length getPrecisionWanted() {
        return precisionWanted;
    }

    public void setPrecisionWanted(Length precisionWanted) {
        Object oldValue = this.precisionWanted;
        this.precisionWanted = precisionWanted;
        firePropertyChange("precisionWanted", oldValue, precisionWanted);
    }

    public int getCalibrationCount() {
        return calibrationCount;
    }

    public void setCalibrationCount(int calibrationCount) {
        int oldValue = this.calibrationCount;
        Length oldPrecision = getPrecisionAverage();
        Length oldConfidence = getPrecisionConfidenceLimit();
        this.calibrationCount = calibrationCount;
        firePropertyChange("calibrationCount", oldValue, calibrationCount);
        if (oldValue != calibrationCount) {
            firePropertyChange("precisionAverage", oldPrecision, getPrecisionAverage());
            firePropertyChange("precisionConfidenceLimit", oldConfidence,
                    getPrecisionConfidenceLimit());
        }
    }

    public void addCalibrationError(Length error) {
        sumOfErrors = sumOfErrors.add(error);
        error = error.convertToUnits(sumOfErrorSquares.getUnits());
        sumOfErrorSquares = sumOfErrorSquares.add(error.multiply(error.getValue()));
        setCalibrationCount(getCalibrationCount() + 1);
    }

    public Length getPrecisionAverage() {
        return calibrationCount > 0
                ? sumOfErrors.multiply(1.0 / calibrationCount)
                : new Length(0, LengthUnit.Millimeters);
    }

    public void setPrecisionAverage(Length precisionAverage) {
        // swallow - computed property
    }

    public Length getPrecisionConfidenceLimit() {
        if (calibrationCount >= 2) {
            Length variance = sumOfErrorSquares.multiply(1.0 / (calibrationCount - 1));
            Length scatter = new Length(
                    Math.sqrt(variance.getValue() / Math.sqrt(calibrationCount)),
                    variance.getUnits());
            return scatter.multiply(1.64);
        }
        return new Length(0, LengthUnit.Millimeters);
    }

    public void setPrecisionConfidenceLimit(Length precisionConfidenceLimit) {
        // swallow - computed property
    }

    public boolean isPrecisionSufficient() {
        if (calibrationCount < calibrateMinStatistic) {
            return false;
        }
        return getPrecisionConfidenceLimit().divide(getPrecisionWanted()) <= 1.0;
    }

    public Location getVisionOffset() {
        if (isVisionEnabled() && visionOffset != null) {
            return visionOffset;
        }
        return Location.origin;
    }

    public void setVisionOffset(Location visionOffset) {
        this.visionOffset = visionOffset;
    }

    public void resetCalibration() {
        setVisionOffset(null);
    }

    public void resetCalibrationStatistics() {
        sumOfErrors = new Length(0, LengthUnit.Millimeters);
        sumOfErrorSquares = new Length(0, LengthUnit.Millimeters);
        setCalibrationCount(0);
        resetCalibration();
    }

    @Override
    public void findIssues(Solutions solutions) {
        super.findIssues(solutions);

        if (hardwareId == null) {
            return;
        }

        if (slotAddress != null && getSlot().getLocation() == null) {
            solutions.add(new Solutions.PlainIssue(
                    this,
                    "Feeder slot has no configured location",
                    "Select the feeder in the Feeders tab and make sure the slot has a set location",
                    Solutions.Severity.Error,
                    "https://github.com/openpnp/openpnp/wiki/Photon-Feeder#slots-and-feeder-locations"
            ));
        }

        if (offset == null) {
            solutions.add(new Solutions.PlainIssue(
                    this,
                    "Feeder has no configured offset",
                    "Select the feeder in the Feeders tab and make sure the feeder has an offset location from the slot",
                    Solutions.Severity.Error,
                    "https://github.com/openpnp/openpnp/wiki/Photon-Feeder#slots-and-feeder-locations"
            ));
        }
    }

    @Override
    public void prepareForJob(boolean visit) throws Exception {
        for (int i = 0; i <= photonProperties.getFeederCommunicationMaxRetry(); i++) {
            findSlotAddressIfNeeded();

            initializeIfNeeded();

            if (initialized) {
                verifyFeederLocationIsFullyConfigured();

                super.prepareForJob(visit);

                if (visit && visionOffset == null
                        && calibrationTrigger != CalibrationTrigger.None) {
                    performSprocketCalibration();
                }
                return;
            }
        }

        throw new Exception("Failed to find and initialize the feeder");
    }

    public void findSlotAddress() throws Exception {
        findSlotAddress(true);
    }

    private void findSlotAddress(boolean force) throws Exception {
        if (slotAddress != null && !force) {
            return;
        }

        GetFeederAddress getFeederAddress = new GetFeederAddress(hardwareId);
        GetFeederAddress.Response response = getFeederAddress.send(photonBus);

        if (response == null) {
            setSlotAddress(null);
            return;
        }
        setSlotAddress(response.fromAddress);
    }

    private void findSlotAddressIfNeeded() throws Exception {
        findSlotAddress(false);
    }

    public void initializeIfNeeded() throws Exception {
        if (initialized || slotAddress == null) {
            return;
        }

        InitializeFeeder initializeFeeder = new InitializeFeeder(slotAddress, hardwareId);
        InitializeFeeder.Response response = initializeFeeder.send(photonBus);

        if (response == null) {
            slotAddress = null;
        } else if (response.error == ErrorTypes.WRONG_FEEDER_UUID) {
            PhotonFeeder otherFeeder = findByHardwareId(response.uuid);

            // If we don't know about that feeder, let's go ahead and create it
            if (otherFeeder == null) {
                otherFeeder = new PhotonFeeder();
                otherFeeder.setHardwareId(response.uuid);
                Configuration.get().getMachine().addFeeder(otherFeeder);
            }

            // This other feeder is in the slot we thought we were
            otherFeeder.setSlotAddress(response.fromAddress);
        } else {
            initialized = true;
        }
    }

    static Actuator getDataActuator() {
        Machine machine = Configuration.get().getMachine();

        Actuator actuator = machine.getActuatorByName(ACTUATOR_DATA_NAME);

        if (actuator == null) {
            actuator = createDefaultActuator(machine);
        }

        return actuator;
    }

    private static Actuator createDefaultActuator(Machine machine) {
        Actuator actuator;
        actuator = new ReferenceActuator();
        actuator.setName(ACTUATOR_DATA_NAME);

        for (Driver driver : machine.getDrivers()) {
            if(! (driver instanceof GcodeDriver)) {
                continue;
            }
            GcodeDriver gcodeDriver = (GcodeDriver) driver;
            gcodeDriver.setCommand(actuator, GcodeDriver.CommandType.ACTUATOR_READ_COMMAND, "M485 {Value}");
            gcodeDriver.setCommand(actuator, GcodeDriver.CommandType.ACTUATOR_READ_REGEX, "rs485-reply: (?<Value>.*)");
            break;  // Only set this on 1 GCodeDriver
        }

        try {
            machine.addActuator(actuator);
        } catch (Exception exception) {
            exception.printStackTrace(); // TODO Probably need to log this, figure out why it can happen first
        }
        return actuator;
    }

    private void feed(Nozzle nozzle, int distance_mm) throws Exception {
        for (int i = 0; i <= photonProperties.getFeederCommunicationMaxRetry(); i++) {
            findSlotAddressIfNeeded();
            initializeIfNeeded();

            if (!initialized) {
                continue;
            }

            verifyFeederLocationIsFullyConfigured();

            MoveFeedForward moveFeedForward = new MoveFeedForward(slotAddress, distance_mm * 10);
            MoveFeedForward.Response moveFeedForwardResponse = moveFeedForward.send(photonBus);

            if (moveFeedForwardResponse == null) {
                slotAddress = null;
                initialized = false;
                throw new FeedFailureException("Feed command timed out");
            } else if (moveFeedForwardResponse.error == ErrorTypes.UNINITIALIZED_FEEDER) {
                slotAddress = null;
                initialized = false;
                continue;  // We'll initialize it on a retry
            }

            // The feeder gives us expectedTimeToFeed, but it is way too conservative.
            // Use expectedTimeToFeed to bound how long we will wait,
            // but use polling to check the status of the feed.
            Duration expectedFeedDuration = Duration.ofMillis(moveFeedForwardResponse.expectedTimeToFeed);
            long endTimeNanos = System.nanoTime() + expectedFeedDuration.toNanos() * 3;
            for (int j = 0; j <= photonProperties.getFeederCommunicationMaxRetry() || System.nanoTime() <= endTimeNanos; j++) {
                Thread.sleep(50); // MAGIC: this feels like a good number, there is no particular reason it is this way.

                if (j == 0 && nozzle != null && Configuration.get().getMachine().isHomed() && getMoveWhileFeeding()) {
                    MovableUtils.moveToLocationAtSafeZ(nozzle, getPickLocation().deriveLengths(null, null, nozzle.getEffectiveSafeZ(), null));
                }

                MoveFeedStatus moveFeedStatus = new MoveFeedStatus(slotAddress);
                MoveFeedStatus.Response moveFeedStatusResponse = moveFeedStatus.send(photonBus);

                if (moveFeedStatusResponse == null) {
                    continue; // Timeout. retry after delay.
                }

                if (moveFeedStatusResponse.error == ErrorTypes.NONE) {
                    return;
                } else if (moveFeedStatusResponse.error == ErrorTypes.COULD_NOT_REACH) {
                    throw new FeedFailureException("Feeder could not reach its destination.");
                }
            }

            throw new FeedFailureException("Feeder timed out when we requested a feed status update.");
        }

        throw new FeedFailureException("Failed to feed for an unknown reason. Is the feeder inserted?");
    }

    @Override
    public void feed(Nozzle nozzle) throws Exception {
        switch (getFeedOptions()) {
        case Normal:
            break;
        case SkipNext:
            setFeedOptions(FeedOptions.Normal);
            return;
        case Disable:
            return;
        }

        assertCalibrated(false);
        feed(nozzle, partPitch);
        assertCalibrated(true);
    }

    public void feedOneMm() throws Exception {
        feed(null, 1);
    }

    @Override
    public String getPropertySheetHolderTitle() {
        String classSimpleName = getClass().getSimpleName();
        if (hardwareId == null) {
            return String.format("Unconfigured %s", classSimpleName);
        } else {
            return String.format("%s %s", classSimpleName, getName());
        }
    }

    @Override
    public PropertySheet[] getPropertySheets() {
        List<PropertySheet> sheets = new ArrayList<>();

        if (hardwareId != null) {
            sheets.add(new FeederPropertySheet(this));
        }

        sheets.add(new GlobalConfigPropertySheet());

        return sheets.toArray(new PropertySheet[0]);
    }

    @Override
    public PropertySheetHolder[] getChildPropertySheetHolders() {
        return new PropertySheetHolder[0];
    }

    @Override
    public Action[] getPropertySheetHolderActions() {
        return new Action[0];
    }

    @Override
    public Wizard getConfigurationWizard() {
        return null;
    }

    @Override
    public String getName() {
        if (hardwareId == null) {
            return String.format("Unconfigured %s", getClass().getSimpleName());
        }

        StringBuilder result = new StringBuilder();
        result.append(name);
        result.append(" (Slot: ");

        if (slotAddress == null) {
            result.append("None");
        } else {
            result.append(slotAddress);
        }

        result.append(")");

        return result.toString();
    }

    @Override
    public void setName(String name) {
        Matcher matcher = Pattern.compile("(\\(Slot: [\\w+]+\\))").matcher(name);
        while (matcher.find()) {
            name = name.replace(matcher.group(), "");
        }

        name = name.trim();

        super.setName(name);
    }

    /**
     * The PhotonFeeder assumes you have a physical slot that is numbered 1 - 254. That
     * value is also used in the protocol as the address of the feeder once the feeder
     * is initialized.
     *
     * @return The slot address of this feeder or null if it doesn't have one.
     */
    public Integer getSlotAddress() {
        return slotAddress;
    }

    public PhotonFeederSlots.Slot getSlot() {
        if (slotAddress == null) {
            return null;
        }

        return photonProperties.getFeederSlots().getSlot(slotAddress);
    }

    public void setSlotAddress(Integer slotAddress) {
        PhotonFeederSlots.Slot oldSlot = getSlot();
        Integer oldValue = this.slotAddress;
        String oldName = this.getName();

        if (slotAddress != null) {
            // Find any other photon feeders and if they have this slot address, set their address to null
            PhotonFeeder otherFeeder = findBySlotAddress(slotAddress);
            if (otherFeeder != null) {
                otherFeeder.slotAddress = null;
                otherFeeder.initialized = false;
            }
        }

        this.slotAddress = slotAddress;

        firePropertyChange("slotAddress", oldValue, slotAddress);
        firePropertyChange("slot", oldSlot, getSlot());
        firePropertyChange("name", oldName, getName());
    }

    public String getHardwareId() {
        return hardwareId;
    }

    public void setHardwareId(String hardwareId) {
        String oldValue = this.hardwareId;
        this.hardwareId = hardwareId;

        if (getClass().getSimpleName().equals(name)) {
            name = hardwareId;
        }

        firePropertyChange("hardwareId", oldValue, hardwareId);
    }

    @Override
    public boolean isEnabled() {
        return super.isEnabled() &&
                hardwareId != null &&
                partId != null &&
                slotAddress != null &&
                offset != null &&
                getSlot().getLocation() != null;
    }

    public boolean isInitialized() {
        return initialized;
    }

    public void setPartPitch(int partPitch) {
        this.partPitch = partPitch;
    }

    public int getPartPitch() {
        return partPitch;
    }

    public static PhotonFeeder findByHardwareId(String hardwareId) {
        for (Feeder feeder : Configuration.get().getMachine().getFeeders()) {
            if (!(feeder instanceof PhotonFeeder)) {
                continue;
            }

            PhotonFeeder photonFeeder = (PhotonFeeder) feeder;

            // Are we explicitly asking for feeders with null hardware ID?
            if (photonFeeder.hardwareId == null && hardwareId == null) {
                return photonFeeder;
            }

            if (photonFeeder.hardwareId != null && photonFeeder.hardwareId.equals(hardwareId)) {
                return photonFeeder;
            }
        }

        return null;
    }

    public static PhotonFeeder findBySlotAddress(int slotAddress) {
        for (Feeder feeder : Configuration.get().getMachine().getFeeders()) {
            if (!(feeder instanceof PhotonFeeder)) {
                continue;
            }

            PhotonFeeder photonFeeder = (PhotonFeeder) feeder;

            if (photonFeeder.slotAddress != null && photonFeeder.slotAddress.equals(slotAddress)) {
                return photonFeeder;
            }
        }

        return null;
    }

    public enum FeederSearchState {
        UNKNOWN,
        SEARCHING,
        FOUND,
        MISSING
    }

    public interface FeederSearchProgressConsumer {
        void accept(int feederAddress, FeederSearchState feederSearchState);
    }

    public static void findAllFeeders(FeederSearchProgressConsumer progressUpdate) throws Exception {
        Logger.info("Searching for Photon Feeders");
        Machine machine = Configuration.get().getMachine();
        PhotonProperties photonProperties = new PhotonProperties(machine);
        int maxFeederAddress = photonProperties.getMaxFeederAddress();
        Logger.debug("Max Photon feeder address: " + maxFeederAddress);

        List<PhotonFeeder> feedersToAdd = new ArrayList<>();

        for (int address = 1; address <= maxFeederAddress; address++) {
            Logger.debug("Querying Photon feeder address: " + address);

            if (progressUpdate != null) {
                progressUpdate.accept(address, FeederSearchState.SEARCHING);
            }

            GetFeederId getFeederId = new GetFeederId(address);
            GetFeederId.Response response = getFeederId.send(photonBus);

            if (progressUpdate != null) {
                progressUpdate.accept(address, response == null ? FeederSearchState.MISSING : FeederSearchState.FOUND);
            }

            if (response == null) {
                PhotonFeeder otherFeeder = findBySlotAddress(address);
                if (otherFeeder != null) {
                    otherFeeder.slotAddress = null;
                    otherFeeder.initialized = false;
                }
            } else {
                PhotonFeeder otherFeeder = findByHardwareId(response.uuid);
                if (otherFeeder == null) {
                    // Try to find an existing feeder without a hardware id before making a new one
                    otherFeeder = findByHardwareId(null);
                    if (otherFeeder == null) {
                        otherFeeder = new PhotonFeeder();
                        feedersToAdd.add(otherFeeder);
                    }
                }

                otherFeeder.setHardwareId(response.uuid);
                otherFeeder.setSlotAddress(address);

                Logger.trace("Found feeder with hardware uuid " + otherFeeder.getHardwareId() + " at address " + otherFeeder.getSlotAddress());
            }
        }

        for (PhotonFeeder feeder : feedersToAdd) {
            Configuration.get().getMachine().addFeeder(feeder);
        }
    }

    @Override
    public boolean canTakeBackPart() {
        return getFeedOptions() == FeedOptions.Normal;
    }

    @Override
    public void takeBackPart(Nozzle nozzle) throws Exception {
        super.takeBackPart(nozzle);
        putPartBack(nozzle);
        setFeedOptions(FeedOptions.SkipNext);
    }

    @Override
    public boolean supportsFeedOptions() {
        return true;
    }
}
