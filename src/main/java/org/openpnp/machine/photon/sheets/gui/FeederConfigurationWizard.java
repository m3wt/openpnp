package org.openpnp.machine.photon.sheets.gui;

import java.awt.Color;
import java.awt.event.ActionEvent;

import javax.swing.AbstractAction;
import javax.swing.Action;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.border.TitledBorder;

import org.jdesktop.beansbinding.AutoBinding;
import org.jdesktop.beansbinding.AutoBinding.UpdateStrategy;
import org.jdesktop.beansbinding.BeanProperty;
import org.jdesktop.beansbinding.Bindings;
import org.openpnp.Translations;
import org.openpnp.gui.MainFrame;
import org.openpnp.gui.components.LocationButtonsPanel;
import org.openpnp.gui.support.AbstractConfigurationWizard;
import org.openpnp.gui.support.DoubleConverter;
import org.openpnp.gui.support.IdentifiableListCellRenderer;
import org.openpnp.gui.support.IntegerConverter;
import org.openpnp.gui.support.LengthConverter;
import org.openpnp.gui.support.MutableLocationProxy;
import org.openpnp.gui.support.PartsComboBoxModel;
import org.openpnp.machine.photon.PhotonFeeder;
import org.openpnp.model.Configuration;
import org.openpnp.model.Part;
import org.openpnp.util.FeederVisionHelper.PipelineType;
import org.openpnp.util.UiUtils;
import org.openpnp.vision.pipeline.CvPipeline;
import org.openpnp.vision.pipeline.ui.CvPipelineEditor;
import org.openpnp.vision.pipeline.ui.CvPipelineEditorDialog;

import com.jgoodies.forms.layout.ColumnSpec;
import com.jgoodies.forms.layout.FormLayout;
import com.jgoodies.forms.layout.FormSpecs;
import com.jgoodies.forms.layout.RowSpec;

public class FeederConfigurationWizard extends AbstractConfigurationWizard {
	private final PhotonFeeder feeder;
	
	private final JLabel hardwareIdValue;
	private final JLabel slotAddressValue;
	private final JComboBox partCb;
	private final JTextField partPitchTf;
	private final JTextField feedRetryCountTf;
	private final JTextField pickRetryCountTf;
	private final JTextField xSlotTf;
	private final JTextField ySlotTf;
	private final JTextField zSlotTf;
	private final JTextField rotSlotTf;
	private final JTextField xOffsetTf;
	private final JTextField yOffsetTf;
	private final JTextField zOffsetTf;
	private final JTextField rotOffsetTf;
	private final LocationButtonsPanel offsetLocationPanel;
	private final JLabel moveWhileFeedingLabel;
	private final JCheckBox moveWhileFeedingCheckBox;
	private final LocationButtonsPanel slotLocationPanel;

	// Vision panel fields
	private final JTextField xHole1Tf;
	private final JTextField yHole1Tf;
	private final JTextField xHole2Tf;
	private final JTextField yHole2Tf;
	private final LocationButtonsPanel hole1LocationPanel;
	private final LocationButtonsPanel hole2LocationPanel;
	private final JCheckBox normalizePickLocationCb;
	private final JCheckBox snapToAxisCb;
	private final JComboBox<PipelineType> pipelineTypeCb;
	private final JComboBox<PhotonFeeder.CalibrationTrigger> calibrationTriggerCb;
	private final JTextField feedPitchTf;
	private final JTextField precisionWantedTf;
	private final JTextField precisionAverageTf;
	private final JTextField precisionConfidenceTf;
	private final JTextField calibrationCountTf;

	/**
	 * Create the panel.
	 */
	public FeederConfigurationWizard(PhotonFeeder feeder) {
		this.feeder = feeder;
		
		JPanel infoPanel = new JPanel();
		contentPanel.add(infoPanel);
		infoPanel.setBorder(new TitledBorder(null, Translations.getString("FeederConfigurationWizard.InfoPanel.Border.title"), TitledBorder.LEADING, TitledBorder.TOP, null, null)); //$NON-NLS-1$
		infoPanel.setLayout(new FormLayout(new ColumnSpec[] {
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.DEFAULT_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,
				ColumnSpec.decode("max(50dlu;pref)"), //$NON-NLS-1$
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.BUTTON_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.PREF_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,},
			new RowSpec[] {
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,}));
		
		JLabel hardwareIdLabel = new JLabel(Translations.getString("FeederConfigurationWizard.InfoPanel.hardwareIdLabel.text")); //$NON-NLS-1$
		infoPanel.add(hardwareIdLabel, "2, 2, left, center"); //$NON-NLS-1$
		
		hardwareIdValue = new JLabel(""); //$NON-NLS-1$
		infoPanel.add(hardwareIdValue, "4, 2, 5, 1, left, center"); //$NON-NLS-1$
		
		JLabel slotAddressLabel = new JLabel(Translations.getString("FeederConfigurationWizard.InfoPanel.slotAddressLabel.text")); //$NON-NLS-1$
		infoPanel.add(slotAddressLabel, "2, 4"); //$NON-NLS-1$

		slotAddressValue = new JLabel(""); //$NON-NLS-1$
		infoPanel.add(slotAddressValue, "4, 4"); //$NON-NLS-1$

		JButton findButton = new JButton(findSlotAddressAction);
		infoPanel.add(findButton, "6, 4"); //$NON-NLS-1$
		
		JPanel partPanel = new JPanel();
		partPanel.setBorder(new TitledBorder(null, Translations.getString("FeederConfigurationWizard.PartPanel.Border.title"), TitledBorder.LEADING, TitledBorder.TOP, null, new Color(0, 0, 0))); //$NON-NLS-1$
		contentPanel.add(partPanel);
		partPanel.setLayout(new FormLayout(new ColumnSpec[] {
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.DEFAULT_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.DEFAULT_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.BUTTON_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,
				ColumnSpec.decode("max(50dlu;default)"), //$NON-NLS-1$
				FormSpecs.RELATED_GAP_COLSPEC,},
			new RowSpec[] {
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,}));
		
		JLabel partLabel = new JLabel(Translations.getString("FeederConfigurationWizard.PartPanel.partLabel.text")); //$NON-NLS-1$
		partPanel.add(partLabel, "2, 2, right, default"); //$NON-NLS-1$

		partCb = new JComboBox();
		partPanel.add(partCb, "4, 2, 5, 1, fill, default"); //$NON-NLS-1$
		partCb.setModel(new PartsComboBoxModel());
        partCb.setRenderer(new IdentifiableListCellRenderer<Part>());
		
		JLabel partPitchLabel = new JLabel(Translations.getString("FeederConfigurationWizard.PartPanel.partPitchLabel.text")); //$NON-NLS-1$
		partPanel.add(partPitchLabel, "2, 4, right, default"); //$NON-NLS-1$
		
		partPitchTf = new JTextField();
		partPanel.add(partPitchTf, "4, 4, fill, default"); //$NON-NLS-1$
		partPitchTf.setColumns(10);
		
		JButton feedButton = new JButton(feedAction);
		partPanel.add(feedButton, "6, 4"); //$NON-NLS-1$

		JButton feedOneMmButton = new JButton(feedOneMmAction);
		partPanel.add(feedOneMmButton, "8, 4"); //$NON-NLS-1$
		
		JLabel feedRetryLabel = new JLabel(Translations.getString("FeederConfigurationWizard.PartPanel.feedRetryLabel.text")); //$NON-NLS-1$
		partPanel.add(feedRetryLabel, "2, 6, right, default"); //$NON-NLS-1$
		
		feedRetryCountTf = new JTextField();
		partPanel.add(feedRetryCountTf, "4, 6, fill, default"); //$NON-NLS-1$
		feedRetryCountTf.setColumns(10);
		
		JLabel pickRetryLabel = new JLabel(Translations.getString("FeederConfigurationWizard.PartPanel.pickRetryLabel.text")); //$NON-NLS-1$
		partPanel.add(pickRetryLabel, "2, 8, right, default"); //$NON-NLS-1$
		
		pickRetryCountTf = new JTextField();
		partPanel.add(pickRetryCountTf, "4, 8, fill, default"); //$NON-NLS-1$
		pickRetryCountTf.setColumns(10);
		
		JPanel locationPanel = new JPanel();
		locationPanel.setBorder(new TitledBorder(null, Translations.getString("FeederConfigurationWizard.LocationPanel.Border.title"), TitledBorder.LEADING, TitledBorder.TOP, null, null)); //$NON-NLS-1$
		contentPanel.add(locationPanel);
		locationPanel.setLayout(new FormLayout(new ColumnSpec[] {
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.DEFAULT_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.DEFAULT_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.DEFAULT_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.DEFAULT_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.DEFAULT_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.DEFAULT_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,},
			new RowSpec[] {
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,
				FormSpecs.RELATED_GAP_ROWSPEC,}));
		
		JLabel xOffsetLabel = new JLabel("X"); //$NON-NLS-1$
		locationPanel.add(xOffsetLabel, "4, 2, center, center"); //$NON-NLS-1$
		
		JLabel yOffsetLabel = new JLabel("Y"); //$NON-NLS-1$
		locationPanel.add(yOffsetLabel, "6, 2, center, center"); //$NON-NLS-1$
		
		JLabel zOffsetLabel = new JLabel("Z"); //$NON-NLS-1$
		locationPanel.add(zOffsetLabel, "8, 2, center, center"); //$NON-NLS-1$
		
		JLabel rotationOffsetLabel = new JLabel(Translations.getString("FeederConfigurationWizard.LocationPanel.rotationOffsetLabel.text")); //$NON-NLS-1$
		locationPanel.add(rotationOffsetLabel, "10, 2, center, center"); //$NON-NLS-1$
		
		JLabel slotLocationLabel = new JLabel(Translations.getString("FeederConfigurationWizard.LocationPanel.slotLocationLabel.text")); //$NON-NLS-1$
		locationPanel.add(slotLocationLabel, "2, 4, right, center"); //$NON-NLS-1$
		
		xSlotTf = new JTextField();
		locationPanel.add(xSlotTf, "4, 4, left, center"); //$NON-NLS-1$
		xSlotTf.setColumns(10);
		
		ySlotTf = new JTextField();
		locationPanel.add(ySlotTf, "6, 4, left, center"); //$NON-NLS-1$
		ySlotTf.setColumns(10);
		
		zSlotTf = new JTextField();
		locationPanel.add(zSlotTf, "8, 4, left, center"); //$NON-NLS-1$
		zSlotTf.setColumns(10);
		
		rotSlotTf = new JTextField();
		locationPanel.add(rotSlotTf, "10, 4, left, center"); //$NON-NLS-1$
		rotSlotTf.setColumns(10);

		slotLocationPanel = new LocationButtonsPanel(xSlotTf, ySlotTf, zSlotTf, rotSlotTf);
		locationPanel.add(slotLocationPanel, "12, 4, left, top"); //$NON-NLS-1$
		
		JLabel offsetLabel = new JLabel(Translations.getString("FeederConfigurationWizard.LocationPanel.offsetLabel.text")); //$NON-NLS-1$
		locationPanel.add(offsetLabel, "2, 6, right, center"); //$NON-NLS-1$
		
		xOffsetTf = new JTextField();
		locationPanel.add(xOffsetTf, "4, 6, left, center"); //$NON-NLS-1$
		xOffsetTf.setColumns(10);
		
		yOffsetTf = new JTextField();
		locationPanel.add(yOffsetTf, "6, 6, left, center"); //$NON-NLS-1$
		yOffsetTf.setColumns(10);
		
		zOffsetTf = new JTextField();
		locationPanel.add(zOffsetTf, "8, 6, left, center"); //$NON-NLS-1$
		zOffsetTf.setColumns(10);
		
		rotOffsetTf = new JTextField();
		locationPanel.add(rotOffsetTf, "10, 6, left, center"); //$NON-NLS-1$
		rotOffsetTf.setColumns(10);

		offsetLocationPanel = new LocationButtonsPanel(xOffsetTf, yOffsetTf, zOffsetTf, rotOffsetTf);
		locationPanel.add(offsetLocationPanel, "12, 6, left, top"); //$NON-NLS-1$

		moveWhileFeedingLabel = new JLabel(Translations.getString("FeederConfigurationWizard.LocationPanel.moveWhileFeedingLabel.text"));
		locationPanel.add(moveWhileFeedingLabel, "2, 8, right, default"); //$NON-NLS-1$
		moveWhileFeedingLabel.setToolTipText(Translations.getString("FeederConfigurationWizard.LocationPanel.moveWhileFeedingLabel.toolTipText"));

		moveWhileFeedingCheckBox = new JCheckBox();
		locationPanel.add(moveWhileFeedingCheckBox, "4, 8, left, default"); //$NON-NLS-1$
		moveWhileFeedingCheckBox.setToolTipText(Translations.getString("FeederConfigurationWizard.LocationPanel.moveWhileFeedingLabel.toolTipText"));

		// Vision panel
		JPanel visionPanel = new JPanel();
		visionPanel.setBorder(new TitledBorder(null,
				Translations.getString("FeederConfigurationWizard.VisionPanel.Border.title"),
				TitledBorder.LEADING, TitledBorder.TOP, null, null));
		contentPanel.add(visionPanel);
		visionPanel.setLayout(new FormLayout(new ColumnSpec[] {
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.DEFAULT_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.DEFAULT_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.DEFAULT_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.DEFAULT_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,
				FormSpecs.DEFAULT_COLSPEC,
				FormSpecs.RELATED_GAP_COLSPEC,},
			new RowSpec[] {
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,   // row 2: hole1
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,   // row 4: hole2
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,   // row 6: normalize / snap to axis
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,   // row 8: auto-setup / preview
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,   // row 10: pipeline type / edit / reset
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,   // row 12: calibration trigger / feed pitch
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,   // row 14: precision wanted / average
				FormSpecs.RELATED_GAP_ROWSPEC,
				FormSpecs.DEFAULT_ROWSPEC,   // row 16: confidence / count / reset stats
				FormSpecs.RELATED_GAP_ROWSPEC,}));

		// Hole 1
		JLabel hole1Label = new JLabel(
				Translations.getString("FeederConfigurationWizard.VisionPanel.hole1Label.text"));
		visionPanel.add(hole1Label, "2, 2, right, center");

		xHole1Tf = new JTextField();
		xHole1Tf.setColumns(10);
		visionPanel.add(xHole1Tf, "4, 2, left, center");

		yHole1Tf = new JTextField();
		yHole1Tf.setColumns(10);
		visionPanel.add(yHole1Tf, "6, 2, left, center");

		hole1LocationPanel = new LocationButtonsPanel(xHole1Tf, yHole1Tf, null, null);
		visionPanel.add(hole1LocationPanel, "8, 2, left, top");

		// Hole 2
		JLabel hole2Label = new JLabel(
				Translations.getString("FeederConfigurationWizard.VisionPanel.hole2Label.text"));
		visionPanel.add(hole2Label, "2, 4, right, center");

		xHole2Tf = new JTextField();
		xHole2Tf.setColumns(10);
		visionPanel.add(xHole2Tf, "4, 4, left, center");

		yHole2Tf = new JTextField();
		yHole2Tf.setColumns(10);
		visionPanel.add(yHole2Tf, "6, 4, left, center");

		hole2LocationPanel = new LocationButtonsPanel(xHole2Tf, yHole2Tf, null, null);
		visionPanel.add(hole2LocationPanel, "8, 4, left, top");

		// Normalize / Snap to Axis
		JLabel normalizeLabel = new JLabel(
				Translations.getString("FeederConfigurationWizard.VisionPanel.normalizeLabel.text"));
		visionPanel.add(normalizeLabel, "2, 6, right, default");

		normalizePickLocationCb = new JCheckBox();
		visionPanel.add(normalizePickLocationCb, "4, 6, left, default");

		JLabel snapToAxisLabel = new JLabel(
				Translations.getString("FeederConfigurationWizard.VisionPanel.snapToAxisLabel.text"));
		visionPanel.add(snapToAxisLabel, "6, 6, right, default");

		snapToAxisCb = new JCheckBox();
		visionPanel.add(snapToAxisCb, "8, 6, left, default");

		// Auto-Setup / Preview
		JButton autoSetupButton = new JButton(autoSetupAction);
		visionPanel.add(autoSetupButton, "2, 8, 3, 1");

		JButton showFeaturesButton = new JButton(showFeaturesAction);
		visionPanel.add(showFeaturesButton, "6, 8, 3, 1");

		// Pipeline Type / Edit / Reset
		JLabel pipelineTypeLabel = new JLabel(
				Translations.getString("FeederConfigurationWizard.VisionPanel.pipelineTypeLabel.text"));
		visionPanel.add(pipelineTypeLabel, "2, 10, right, default");

		pipelineTypeCb = new JComboBox<>(PipelineType.values());
		visionPanel.add(pipelineTypeCb, "4, 10, fill, default");

		JButton editPipelineButton = new JButton(editPipelineAction);
		visionPanel.add(editPipelineButton, "6, 10");

		JButton resetPipelineButton = new JButton(resetPipelineAction);
		visionPanel.add(resetPipelineButton, "8, 10");

		// Calibration Trigger / Feed Pitch
		JLabel calibrationTriggerLabel = new JLabel(
				Translations.getString("FeederConfigurationWizard.VisionPanel.calibrationTriggerLabel.text"));
		visionPanel.add(calibrationTriggerLabel, "2, 12, right, default");

		calibrationTriggerCb = new JComboBox<>(PhotonFeeder.CalibrationTrigger.values());
		visionPanel.add(calibrationTriggerCb, "4, 12, fill, default");

		JLabel feedPitchLabel = new JLabel(
				Translations.getString("FeederConfigurationWizard.VisionPanel.feedPitchLabel.text"));
		visionPanel.add(feedPitchLabel, "6, 12, right, default");

		feedPitchTf = new JTextField();
		feedPitchTf.setColumns(10);
		visionPanel.add(feedPitchTf, "8, 12, fill, default");

		// Precision Wanted / Average
		JLabel precisionWantedLabel = new JLabel(
				Translations.getString("FeederConfigurationWizard.VisionPanel.precisionWantedLabel.text"));
		visionPanel.add(precisionWantedLabel, "2, 14, right, default");

		precisionWantedTf = new JTextField();
		precisionWantedTf.setColumns(10);
		visionPanel.add(precisionWantedTf, "4, 14, fill, default");

		JLabel precisionAverageLabel = new JLabel(
				Translations.getString("FeederConfigurationWizard.VisionPanel.precisionAverageLabel.text"));
		visionPanel.add(precisionAverageLabel, "6, 14, right, default");

		precisionAverageTf = new JTextField();
		precisionAverageTf.setColumns(10);
		precisionAverageTf.setEditable(false);
		visionPanel.add(precisionAverageTf, "8, 14, fill, default");

		// Confidence / Count / Reset Stats
		JLabel precisionConfidenceLabel = new JLabel(
				Translations.getString("FeederConfigurationWizard.VisionPanel.precisionConfidenceLabel.text"));
		visionPanel.add(precisionConfidenceLabel, "2, 16, right, default");

		precisionConfidenceTf = new JTextField();
		precisionConfidenceTf.setColumns(10);
		precisionConfidenceTf.setEditable(false);
		visionPanel.add(precisionConfidenceTf, "4, 16, fill, default");

		JLabel calibrationCountLabel = new JLabel(
				Translations.getString("FeederConfigurationWizard.VisionPanel.calibrationCountLabel.text"));
		visionPanel.add(calibrationCountLabel, "6, 16, right, default");

		calibrationCountTf = new JTextField();
		calibrationCountTf.setColumns(10);
		calibrationCountTf.setEditable(false);
		visionPanel.add(calibrationCountTf, "8, 16, fill, default");

		JButton resetStatsButton = new JButton(resetStatsAction);
		visionPanel.add(resetStatsButton, "10, 16");
	}

	AutoBinding<PhotonFeeder, Object, SlotProxy, Object> binding;
	
	@Override
	public void dispose() {
	    super.dispose();
	    binding.unbind();
	}
	
	@Override
	public void createBindings() {
		LengthConverter lengthConverter = new LengthConverter();
		IntegerConverter intConverter = new IntegerConverter();
		DoubleConverter doubleConverter =
				new DoubleConverter(Configuration.get().getLengthDisplayFormat());

		SlotProxy slotProxy = new SlotProxy();
		binding = Bindings.createAutoBinding(UpdateStrategy.READ,
				feeder, BeanProperty.create("slot"), //$NON-NLS-1$
				slotProxy, BeanProperty.create("slot")); //$NON-NLS-1$
		binding.setSourceNullValue(null);
		binding.bind();
//		bind(UpdateStrategy.READ, feeder, "slot", slotProxy, "slot");

		addWrappedBinding(feeder, "hardwareId", hardwareIdValue, "text"); //$NON-NLS-1$ //$NON-NLS-2$
		bind(UpdateStrategy.READ, slotProxy, "slotAddress", slotAddressValue, "text"); //$NON-NLS-1$ //$NON-NLS-2$

		addWrappedBinding(feeder, "part", partCb, "selectedItem"); //$NON-NLS-1$ //$NON-NLS-2$
		addWrappedBinding(feeder, "partPitch", partPitchTf, "text", intConverter); //$NON-NLS-1$ //$NON-NLS-2$
		addWrappedBinding(feeder, "feedRetryCount", feedRetryCountTf, "text", intConverter); //$NON-NLS-1$ //$NON-NLS-2$
		addWrappedBinding(feeder, "pickRetryCount", pickRetryCountTf, "text", intConverter); //$NON-NLS-1$ //$NON-NLS-2$

		bind(UpdateStrategy.READ, slotProxy, "enabled", feedAction, "enabled"); //$NON-NLS-1$ //$NON-NLS-2$
		bind(UpdateStrategy.READ, slotProxy, "enabled", feedOneMmAction, "enabled"); //$NON-NLS-1$ //$NON-NLS-2$

		bind(UpdateStrategy.READ, slotProxy, "enabled", xSlotTf, "enabled"); //$NON-NLS-1$ //$NON-NLS-2$
		bind(UpdateStrategy.READ, slotProxy, "enabled", ySlotTf, "enabled"); //$NON-NLS-1$ //$NON-NLS-2$
		bind(UpdateStrategy.READ, slotProxy, "enabled", zSlotTf, "enabled"); //$NON-NLS-1$ //$NON-NLS-2$
		bind(UpdateStrategy.READ, slotProxy, "enabled", rotSlotTf, "enabled"); //$NON-NLS-1$ //$NON-NLS-2$
		bind(UpdateStrategy.READ, slotProxy, "enabled", slotLocationPanel, "enabled"); //$NON-NLS-1$ //$NON-NLS-2$

		bind(UpdateStrategy.READ, slotProxy, "enabled", xOffsetTf, "enabled"); //$NON-NLS-1$ //$NON-NLS-2$
		bind(UpdateStrategy.READ, slotProxy, "enabled", yOffsetTf, "enabled"); //$NON-NLS-1$ //$NON-NLS-2$
		bind(UpdateStrategy.READ, slotProxy, "enabled", zOffsetTf, "enabled"); //$NON-NLS-1$ //$NON-NLS-2$
		bind(UpdateStrategy.READ, slotProxy, "enabled", rotOffsetTf, "enabled"); //$NON-NLS-1$ //$NON-NLS-2$
		bind(UpdateStrategy.READ, slotProxy, "enabled", offsetLocationPanel, "enabled"); //$NON-NLS-1$ //$NON-NLS-2$

		MutableLocationProxy pickLocation = new MutableLocationProxy();
		bind(AutoBinding.UpdateStrategy.READ_WRITE, slotProxy, "location", pickLocation, "location"); //$NON-NLS-1$ //$NON-NLS-2$
		bind(AutoBinding.UpdateStrategy.READ_WRITE, pickLocation, "lengthX", xSlotTf, "text", lengthConverter); //$NON-NLS-1$ //$NON-NLS-2$
		bind(AutoBinding.UpdateStrategy.READ_WRITE, pickLocation, "lengthY", ySlotTf, "text", lengthConverter); //$NON-NLS-1$ //$NON-NLS-2$
		bind(AutoBinding.UpdateStrategy.READ_WRITE, pickLocation, "lengthZ", zSlotTf, "text", lengthConverter); //$NON-NLS-1$ //$NON-NLS-2$
		bind(AutoBinding.UpdateStrategy.READ_WRITE, pickLocation, "rotation", rotSlotTf, "text", doubleConverter); //$NON-NLS-1$ //$NON-NLS-2$
		bind(AutoBinding.UpdateStrategy.READ, pickLocation, "location", offsetLocationPanel, "baseLocation"); //$NON-NLS-1$ //$NON-NLS-2$

		MutableLocationProxy offsets = new MutableLocationProxy();
		addWrappedBinding(feeder, "offset", offsets, "location"); //$NON-NLS-1$ //$NON-NLS-2$
		bind(AutoBinding.UpdateStrategy.READ_WRITE, offsets, "lengthX", xOffsetTf, "text", lengthConverter); //$NON-NLS-1$ //$NON-NLS-2$
		bind(AutoBinding.UpdateStrategy.READ_WRITE, offsets, "lengthY", yOffsetTf, "text", lengthConverter); //$NON-NLS-1$ //$NON-NLS-2$
		bind(AutoBinding.UpdateStrategy.READ_WRITE, offsets, "lengthZ", zOffsetTf, "text", lengthConverter); //$NON-NLS-1$ //$NON-NLS-2$
		bind(AutoBinding.UpdateStrategy.READ_WRITE, offsets, "rotation", rotOffsetTf, "text", doubleConverter); //$NON-NLS-1$ //$NON-NLS-2$

		addWrappedBinding(feeder, "moveWhileFeeding", moveWhileFeedingCheckBox, "selected"); //$NON-NLS-1$ //$NON-NLS-2$

		// Vision bindings
		MutableLocationProxy hole1Proxy = new MutableLocationProxy();
		addWrappedBinding(feeder, "hole1Location", hole1Proxy, "location"); //$NON-NLS-1$ //$NON-NLS-2$
		bind(AutoBinding.UpdateStrategy.READ_WRITE, hole1Proxy, "lengthX", xHole1Tf, "text", lengthConverter); //$NON-NLS-1$ //$NON-NLS-2$
		bind(AutoBinding.UpdateStrategy.READ_WRITE, hole1Proxy, "lengthY", yHole1Tf, "text", lengthConverter); //$NON-NLS-1$ //$NON-NLS-2$

		MutableLocationProxy hole2Proxy = new MutableLocationProxy();
		addWrappedBinding(feeder, "hole2Location", hole2Proxy, "location"); //$NON-NLS-1$ //$NON-NLS-2$
		bind(AutoBinding.UpdateStrategy.READ_WRITE, hole2Proxy, "lengthX", xHole2Tf, "text", lengthConverter); //$NON-NLS-1$ //$NON-NLS-2$
		bind(AutoBinding.UpdateStrategy.READ_WRITE, hole2Proxy, "lengthY", yHole2Tf, "text", lengthConverter); //$NON-NLS-1$ //$NON-NLS-2$

		addWrappedBinding(feeder, "normalizePickLocation", normalizePickLocationCb, "selected"); //$NON-NLS-1$ //$NON-NLS-2$
		addWrappedBinding(feeder, "snapToAxis", snapToAxisCb, "selected"); //$NON-NLS-1$ //$NON-NLS-2$
		addWrappedBinding(feeder, "pipelineType", pipelineTypeCb, "selectedItem"); //$NON-NLS-1$ //$NON-NLS-2$
		addWrappedBinding(feeder, "calibrationTrigger", calibrationTriggerCb, "selectedItem"); //$NON-NLS-1$ //$NON-NLS-2$
		addWrappedBinding(feeder, "feedPitch", feedPitchTf, "text", lengthConverter); //$NON-NLS-1$ //$NON-NLS-2$
		addWrappedBinding(feeder, "precisionWanted", precisionWantedTf, "text", lengthConverter); //$NON-NLS-1$ //$NON-NLS-2$
		bind(UpdateStrategy.READ, feeder, "precisionAverage", precisionAverageTf, "text", lengthConverter); //$NON-NLS-1$ //$NON-NLS-2$
		bind(UpdateStrategy.READ, feeder, "precisionConfidenceLimit", precisionConfidenceTf, "text", lengthConverter); //$NON-NLS-1$ //$NON-NLS-2$
		bind(UpdateStrategy.READ, feeder, "calibrationCount", calibrationCountTf, "text", intConverter); //$NON-NLS-1$ //$NON-NLS-2$
	}

	private final Action findSlotAddressAction = new AbstractAction(Translations.getString("FeederConfigurationWizard.FindSlotAddressAction.Name")) { //$NON-NLS-1$
		@Override
		public void actionPerformed(ActionEvent e) {
			UiUtils.submitUiMachineTask(feeder::findSlotAddress);
		}
	};

	private final Action feedAction = new AbstractAction(Translations.getString("FeederConfigurationWizard.FeedAction.Name")) { //$NON-NLS-1$
		@Override
		public void actionPerformed(ActionEvent e) {
			UiUtils.submitUiMachineTask(() -> {
				feeder.feed(null); // TODO This probably shouldn't be null
			});
		}
	};

	private final Action feedOneMmAction = new AbstractAction(Translations.getString("FeederConfigurationWizard.FeedOneMmAction.Name")) { //$NON-NLS-1$
		@Override
		public void actionPerformed(ActionEvent e) {
			UiUtils.submitUiMachineTask(() -> {
				feeder.feedOneMm();
			});
		}
	};

	private final Action autoSetupAction = new AbstractAction(
			Translations.getString("FeederConfigurationWizard.VisionPanel.AutoSetupAction.Name")) {
		@Override
		public void actionPerformed(ActionEvent e) {
			UiUtils.submitUiMachineTask(() -> {
				feeder.autoSetup();
			});
		}
	};

	private final Action showFeaturesAction = new AbstractAction(
			Translations.getString("FeederConfigurationWizard.VisionPanel.ShowFeaturesAction.Name")) {
		@Override
		public void actionPerformed(ActionEvent e) {
			UiUtils.submitUiMachineTask(() -> {
				feeder.showFeatures();
			});
		}
	};

	private final Action editPipelineAction = new AbstractAction(
			Translations.getString("FeederConfigurationWizard.VisionPanel.EditPipelineAction.Name")) {
		@Override
		public void actionPerformed(ActionEvent e) {
			UiUtils.messageBoxOnException(() -> {
				CvPipeline pipeline = feeder.getCvPipeline(
						Configuration.get().getMachine().getDefaultHead().getDefaultCamera(),
						false, false);
				CvPipelineEditor editor = new CvPipelineEditor(pipeline);
				JDialog dialog = new CvPipelineEditorDialog(MainFrame.get(),
						feeder.getName() + " Pipeline", editor);
				dialog.setVisible(true);
			});
		}
	};

	private final Action resetPipelineAction = new AbstractAction(
			Translations.getString("FeederConfigurationWizard.VisionPanel.ResetPipelineAction.Name")) {
		@Override
		public void actionPerformed(ActionEvent e) {
			int result = JOptionPane.showConfirmDialog(getTopLevelAncestor(),
					"This will replace the current pipeline with the default. Are you sure?",
					null, JOptionPane.YES_NO_OPTION);
			if (result == JOptionPane.YES_OPTION) {
				feeder.resetPipeline((PipelineType) pipelineTypeCb.getSelectedItem());
			}
		}
	};

	private final Action resetStatsAction = new AbstractAction(
			Translations.getString("FeederConfigurationWizard.VisionPanel.ResetStatsAction.Name")) {
		@Override
		public void actionPerformed(ActionEvent e) {
			feeder.resetCalibrationStatistics();
		}
	};
}
