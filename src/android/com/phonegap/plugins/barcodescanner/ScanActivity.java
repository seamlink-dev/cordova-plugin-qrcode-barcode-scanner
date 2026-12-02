/**
 * Barcode / QR code scanning screen built on CameraX + Google ML Kit.
 *
 * Replaces the legacy ZXing CaptureActivity (android.hardware.Camera API +
 * pure-Java decoding). The UI is built in code so the plugin does not need
 * any Android resources (no R class dependency on the host app package).
 *
 * MIT License.
 */
package com.phonegap.plugins.barcodescanner;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.Image;
import android.media.ToneGenerator;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.Size;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.activity.ComponentActivity;
import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.FocusMeteringAction;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.MeteringPoint;
import androidx.camera.core.Preview;
import androidx.camera.core.TorchState;
import androidx.camera.core.resolutionselector.AspectRatioStrategy;
import androidx.camera.core.resolutionselector.ResolutionSelector;
import androidx.camera.core.resolutionselector.ResolutionStrategy;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class ScanActivity extends ComponentActivity {

    // ---- Intent extras (input) ----
    public static final String EXTRA_PREFER_FRONT_CAMERA = "preferFrontCamera";
    public static final String EXTRA_SHOW_FLIP_CAMERA_BUTTON = "showFlipCameraButton";
    public static final String EXTRA_SHOW_TORCH_BUTTON = "showTorchButton";
    public static final String EXTRA_TORCH_ON = "torchOn";
    public static final String EXTRA_BEEP_ON_SCAN = "beepOnScan";
    public static final String EXTRA_FORMATS = "formats";
    public static final String EXTRA_PROMPT = "prompt";
    public static final String EXTRA_ORIENTATION = "orientation";

    // ---- Result extras (output) ----
    public static final String RESULT_TEXT = "SCAN_RESULT";
    public static final String RESULT_FORMAT = "SCAN_RESULT_FORMAT";
    public static final String RESULT_ERROR = "SCAN_ERROR";
    /** Result code used when the camera could not be started. */
    public static final int RESULT_ERROR_CODE = RESULT_FIRST_USER;

    private static final String LOG_TAG = "BarcodeScanner";
    private static final String DEFAULT_PROMPT = "Place a barcode inside the viewfinder rectangle to scan it.";

    /**
     * Analysis resolution. 720p keeps ML Kit at full camera frame rate on
     * mid-range devices while still resolving typical 1D and 2D codes.
     */
    private static final Size ANALYSIS_RESOLUTION = new Size(1280, 720);

    private PreviewView previewView;
    private TextView torchButton;
    private TextView flipButton;

    private ExecutorService analysisExecutor;
    private com.google.mlkit.vision.barcode.BarcodeScanner scanner;
    private ProcessCameraProvider cameraProvider;
    private Camera camera;
    private Preview preview;
    private ImageAnalysis imageAnalysis;

    private boolean useFrontCamera;
    private boolean showTorchButton;
    private boolean torchOnStart;
    private boolean beepOnScan;

    private final AtomicBoolean finished = new AtomicBoolean(false);

    // ------------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------------

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent intent = getIntent();
        useFrontCamera = intent.getBooleanExtra(EXTRA_PREFER_FRONT_CAMERA, false);
        showTorchButton = intent.getBooleanExtra(EXTRA_SHOW_TORCH_BUTTON, false);
        torchOnStart = intent.getBooleanExtra(EXTRA_TORCH_ON, false);
        beepOnScan = intent.getBooleanExtra(EXTRA_BEEP_ON_SCAN, true);
        boolean showFlipButton = intent.getBooleanExtra(EXTRA_SHOW_FLIP_CAMERA_BUTTON, false);
        String prompt = intent.getStringExtra(EXTRA_PROMPT);
        if (prompt == null) prompt = DEFAULT_PROMPT;

        applyOrientationLock(intent.getStringExtra(EXTRA_ORIENTATION));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        buildUi(prompt, showFlipButton);

        BarcodeScannerOptions options = new BarcodeScannerOptions.Builder()
                .setBarcodeFormats(parseFormats(intent.getStringExtra(EXTRA_FORMATS)))
                .build();
        scanner = BarcodeScanning.getClient(options);
        analysisExecutor = Executors.newSingleThreadExecutor();

        startCamera();
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // The manifest declares orientation changes as handled, so the camera
        // keeps running on rotation; just tell the use cases the new rotation.
        int rotation = getDisplayRotation();
        if (preview != null) preview.setTargetRotation(rotation);
        if (imageAnalysis != null) imageAnalysis.setTargetRotation(rotation);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cameraProvider != null) cameraProvider.unbindAll();
        if (analysisExecutor != null) analysisExecutor.shutdown();
        if (scanner != null) scanner.close();
    }

    // ------------------------------------------------------------------------
    // Camera
    // ------------------------------------------------------------------------

    private void startCamera() {
        final ListenableFuture<ProcessCameraProvider> future = ProcessCameraProvider.getInstance(this);
        future.addListener(() -> {
            try {
                cameraProvider = future.get();
                bindUseCases();
            } catch (Exception e) {
                Log.e(LOG_TAG, "Unable to start camera", e);
                finishWithError("Unable to start camera: " + e.getMessage());
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void bindUseCases() {
        if (cameraProvider == null || isFinishing()) return;

        CameraSelector selector = selectorFor(useFrontCamera);
        if (!hasCamera(selector)) {
            // fall back to whatever camera exists
            useFrontCamera = !useFrontCamera;
            selector = selectorFor(useFrontCamera);
            if (!hasCamera(selector)) {
                finishWithError("No camera available");
                return;
            }
        }

        int rotation = getDisplayRotation();

        preview = new Preview.Builder()
                .setResolutionSelector(new ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                        .build())
                .setTargetRotation(rotation)
                .build();
        preview.setSurfaceProvider(previewView.getSurfaceProvider());

        imageAnalysis = new ImageAnalysis.Builder()
                .setResolutionSelector(new ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(new ResolutionStrategy(ANALYSIS_RESOLUTION,
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                        .build())
                // drop stale frames instead of queueing them -> low latency
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setTargetRotation(rotation)
                .build();
        imageAnalysis.setAnalyzer(analysisExecutor, this::analyze);

        try {
            cameraProvider.unbindAll();
            camera = cameraProvider.bindToLifecycle(this, selector, preview, imageAnalysis);
        } catch (Exception e) {
            Log.e(LOG_TAG, "Use case binding failed", e);
            finishWithError("Unable to open camera: " + e.getMessage());
            return;
        }

        boolean hasFlash = camera.getCameraInfo().hasFlashUnit();
        if (torchButton != null) {
            torchButton.setVisibility(showTorchButton && hasFlash ? View.VISIBLE : View.GONE);
        }
        camera.getCameraInfo().getTorchState().observe(this, state -> {
            if (torchButton != null) torchButton.setSelected(state != null && state == TorchState.ON);
        });
        if (torchOnStart && hasFlash) {
            camera.getCameraControl().enableTorch(true);
            torchOnStart = false; // only for the first camera opened
        }
    }

    private static CameraSelector selectorFor(boolean front) {
        return new CameraSelector.Builder()
                .requireLensFacing(front ? CameraSelector.LENS_FACING_FRONT : CameraSelector.LENS_FACING_BACK)
                .build();
    }

    private boolean hasCamera(CameraSelector selector) {
        try {
            return cameraProvider.hasCamera(selector);
        } catch (Exception e) {
            return false;
        }
    }

    @OptIn(markerClass = ExperimentalGetImage.class)
    private void analyze(@NonNull ImageProxy imageProxy) {
        Image mediaImage = imageProxy.getImage();
        if (mediaImage == null || finished.get()) {
            imageProxy.close();
            return;
        }

        InputImage image = InputImage.fromMediaImage(mediaImage, imageProxy.getImageInfo().getRotationDegrees());
        scanner.process(image)
                .addOnSuccessListener(this::onBarcodesDetected)
                .addOnFailureListener(e -> Log.w(LOG_TAG, "Barcode detection failed", e))
                // the next frame is only delivered once this one is closed
                .addOnCompleteListener(task -> imageProxy.close());
    }

    private void onBarcodesDetected(List<Barcode> barcodes) {
        for (Barcode barcode : barcodes) {
            String value = barcode.getRawValue();
            if (value == null) value = barcode.getDisplayValue();
            if (value == null) continue;
            finishWithResult(value, formatName(barcode.getFormat()));
            return;
        }
    }

    // ------------------------------------------------------------------------
    // Results
    // ------------------------------------------------------------------------

    private void finishWithResult(String text, String format) {
        if (!finished.compareAndSet(false, true)) return;
        if (beepOnScan) beep();

        Intent data = new Intent();
        data.putExtra(RESULT_TEXT, text);
        data.putExtra(RESULT_FORMAT, format);
        setResult(RESULT_OK, data);
        finish();
    }

    private void finishWithError(String message) {
        if (!finished.compareAndSet(false, true)) return;
        Intent data = new Intent();
        data.putExtra(RESULT_ERROR, message);
        setResult(RESULT_ERROR_CODE, data);
        finish();
    }

    private void cancel() {
        if (!finished.compareAndSet(false, true)) return;
        setResult(RESULT_CANCELED);
        finish();
    }

    private void beep() {
        try {
            final ToneGenerator tone = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80);
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, 150);
            new Handler(Looper.getMainLooper()).postDelayed(tone::release, 250);
        } catch (RuntimeException e) {
            // ToneGenerator can fail if the audio system is busy; never block the result on it
            Log.w(LOG_TAG, "Unable to play beep", e);
        }
    }

    // ------------------------------------------------------------------------
    // Formats (names kept compatible with the previous ZXing implementation)
    // ------------------------------------------------------------------------

    static int parseFormats(String formats) {
        if (formats == null || formats.trim().isEmpty()) return Barcode.FORMAT_ALL_FORMATS;

        int mask = 0;
        for (String f : formats.split(",")) {
            String name = f.trim().toUpperCase(Locale.ROOT);
            int value = formatValue(name);
            if (value == 0) {
                Log.w(LOG_TAG, "Barcode format not supported on Android, ignoring: " + name);
            }
            mask |= value;
        }
        return mask == 0 ? Barcode.FORMAT_ALL_FORMATS : mask;
    }

    private static int formatValue(String name) {
        switch (name) {
            case "AZTEC": return Barcode.FORMAT_AZTEC;
            case "CODABAR": return Barcode.FORMAT_CODABAR;
            case "CODE_39": return Barcode.FORMAT_CODE_39;
            case "CODE_93": return Barcode.FORMAT_CODE_93;
            case "CODE_128": return Barcode.FORMAT_CODE_128;
            case "DATA_MATRIX": return Barcode.FORMAT_DATA_MATRIX;
            case "EAN_8": return Barcode.FORMAT_EAN_8;
            case "EAN_13": return Barcode.FORMAT_EAN_13;
            case "ITF": return Barcode.FORMAT_ITF;
            case "PDF_417": return Barcode.FORMAT_PDF417;
            case "QR_CODE": return Barcode.FORMAT_QR_CODE;
            case "UPC_A": return Barcode.FORMAT_UPC_A;
            case "UPC_E": return Barcode.FORMAT_UPC_E;
            default: return 0;
        }
    }

    static String formatName(int format) {
        switch (format) {
            case Barcode.FORMAT_AZTEC: return "AZTEC";
            case Barcode.FORMAT_CODABAR: return "CODABAR";
            case Barcode.FORMAT_CODE_39: return "CODE_39";
            case Barcode.FORMAT_CODE_93: return "CODE_93";
            case Barcode.FORMAT_CODE_128: return "CODE_128";
            case Barcode.FORMAT_DATA_MATRIX: return "DATA_MATRIX";
            case Barcode.FORMAT_EAN_8: return "EAN_8";
            case Barcode.FORMAT_EAN_13: return "EAN_13";
            case Barcode.FORMAT_ITF: return "ITF";
            case Barcode.FORMAT_PDF417: return "PDF_417";
            case Barcode.FORMAT_QR_CODE: return "QR_CODE";
            case Barcode.FORMAT_UPC_A: return "UPC_A";
            case Barcode.FORMAT_UPC_E: return "UPC_E";
            default: return "UNKNOWN";
        }
    }

    // ------------------------------------------------------------------------
    // UI
    // ------------------------------------------------------------------------

    @SuppressLint("ClickableViewAccessibility")
    private void buildUi(String prompt, boolean showFlipButton) {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        previewView = new PreviewView(this);
        previewView.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        // tap to focus
        previewView.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP && camera != null) {
                MeteringPoint point = previewView.getMeteringPointFactory().createPoint(event.getX(), event.getY());
                camera.getCameraControl().startFocusAndMetering(
                        new FocusMeteringAction.Builder(point)
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build());
            }
            return true;
        });
        root.addView(previewView, matchParent());

        root.addView(new ViewfinderView(this), matchParent());

        final TextView promptView = new TextView(this);
        promptView.setText(prompt);
        promptView.setTextColor(Color.WHITE);
        promptView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        promptView.setGravity(Gravity.CENTER);
        promptView.setShadowLayer(4, 0, 0, Color.BLACK);
        int pad = dp(24);
        promptView.setPadding(pad, pad, pad, pad);
        FrameLayout.LayoutParams promptParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        root.addView(promptView, promptParams);

        final LinearLayout bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER);
        bottomBar.setPadding(dp(16), dp(16), dp(16), dp(24));

        torchButton = makeButton("Torch");
        torchButton.setVisibility(View.GONE); // shown once we know the camera has a flash
        torchButton.setOnClickListener(v -> {
            if (camera == null) return;
            Integer state = camera.getCameraInfo().getTorchState().getValue();
            camera.getCameraControl().enableTorch(state == null || state != TorchState.ON);
        });
        bottomBar.addView(torchButton);

        TextView cancelButton = makeButton(getString(android.R.string.cancel));
        cancelButton.setOnClickListener(v -> cancel());
        bottomBar.addView(cancelButton);

        flipButton = makeButton("Flip");
        flipButton.setVisibility(showFlipButton ? View.VISIBLE : View.GONE);
        flipButton.setOnClickListener(v -> {
            useFrontCamera = !useFrontCamera;
            bindUseCases();
        });
        bottomBar.addView(flipButton);

        FrameLayout.LayoutParams barParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        root.addView(bottomBar, barParams);

        // keep prompt and buttons clear of status/navigation bars and cutouts
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            promptView.setPadding(pad + bars.left, pad + bars.top, pad + bars.right, pad);
            bottomBar.setPadding(dp(16) + bars.left, dp(16), dp(16) + bars.right, dp(24) + bars.bottom);
            return insets;
        });

        setContentView(root);
    }

    private TextView makeButton(String label) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextColor(Color.WHITE);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setGravity(Gravity.CENTER);
        b.setMinWidth(dp(96));
        b.setPadding(dp(16), dp(12), dp(16), dp(12));
        b.setClickable(true);
        b.setFocusable(true);

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(24));
        bg.setColor(Color.argb(140, 0, 0, 0));
        bg.setStroke(dp(1), Color.argb(160, 255, 255, 255));
        b.setBackground(bg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(8), 0, dp(8), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void applyOrientationLock(String orientation) {
        if ("portrait".equalsIgnoreCase(orientation)) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
        } else if ("landscape".equalsIgnoreCase(orientation)) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        }
    }

    @SuppressWarnings("deprecation")
    private int getDisplayRotation() {
        if (previewView != null && previewView.getDisplay() != null) {
            return previewView.getDisplay().getRotation();
        }
        return getWindowManager() != null ? getWindowManager().getDefaultDisplay().getRotation() : Surface.ROTATION_0;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    private static FrameLayout.LayoutParams matchParent() {
        return new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
    }

    /**
     * Dims the area outside a centred square and draws corner markers, as a
     * visual aim guide. Detection itself runs on the full frame.
     */
    private static class ViewfinderView extends View {
        private final Paint maskPaint = new Paint();
        private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF frame = new RectF();
        private final Path path = new Path();

        ViewfinderView(Context context) {
            super(context);
            maskPaint.setColor(Color.argb(110, 0, 0, 0));
            cornerPaint.setColor(Color.WHITE);
            cornerPaint.setStyle(Paint.Style.STROKE);
            cornerPaint.setStrokeCap(Paint.Cap.ROUND);
            cornerPaint.setStrokeWidth(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 4, context.getResources().getDisplayMetrics()));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            float size = Math.min(w, h) * 0.7f;
            float left = (w - size) / 2f;
            float top = (h - size) / 2f;
            frame.set(left, top, left + size, top + size);

            canvas.drawRect(0, 0, w, frame.top, maskPaint);
            canvas.drawRect(0, frame.bottom, w, h, maskPaint);
            canvas.drawRect(0, frame.top, frame.left, frame.bottom, maskPaint);
            canvas.drawRect(frame.right, frame.top, w, frame.bottom, maskPaint);

            float c = size * 0.12f;
            path.reset();
            path.moveTo(frame.left, frame.top + c);  path.lineTo(frame.left, frame.top);  path.lineTo(frame.left + c, frame.top);
            path.moveTo(frame.right - c, frame.top); path.lineTo(frame.right, frame.top); path.lineTo(frame.right, frame.top + c);
            path.moveTo(frame.right, frame.bottom - c); path.lineTo(frame.right, frame.bottom); path.lineTo(frame.right - c, frame.bottom);
            path.moveTo(frame.left + c, frame.bottom); path.lineTo(frame.left, frame.bottom); path.lineTo(frame.left, frame.bottom - c);
            canvas.drawPath(path, cornerPaint);
        }
    }
}
