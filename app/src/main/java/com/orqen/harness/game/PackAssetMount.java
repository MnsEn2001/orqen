package com.orqen.harness.game;

import android.content.res.AssetFileDescriptor;
import android.content.res.Resources;
import android.content.res.loader.AssetsProvider;
import android.content.res.loader.ResourcesLoader;
import android.content.res.loader.ResourcesProvider;
import android.os.ParcelFileDescriptor;
import androidx.annotation.RequiresApi;
import java.io.File;
import java.io.IOException;

/** A read-only Android asset provider for exactly one app-created preview pack. */
@RequiresApi(30)
final class PackAssetMount implements AutoCloseable {
    static final String ASSET = "orqen-local-preview.pck";
    private final Resources activityResources;
    private final Resources appResources;
    private final ResourcesLoader loader = new ResourcesLoader();
    private final ResourcesProvider provider;
    private boolean closed;

    PackAssetMount(Resources activityResources, Resources appResources, File pack) throws IOException {
        this.activityResources = activityResources;
        this.appResources = appResources;
        provider = ResourcesProvider.empty(new AssetsProvider() {
            @Override public AssetFileDescriptor loadAssetFd(String path, int accessMode) {
                if (!path.equals(ASSET) && !path.equals("assets/" + ASSET)) return null;
                try {
                    return new AssetFileDescriptor(
                        ParcelFileDescriptor.open(pack, ParcelFileDescriptor.MODE_READ_ONLY), 0, pack.length());
                } catch (IOException e) { return null; }
            }
        });
        loader.addProvider(provider);
        try {
            appResources.addLoaders(loader);
            if (activityResources != appResources) activityResources.addLoaders(loader);
            checkAsset(activityResources, pack.length());
            if (activityResources != appResources) checkAsset(appResources, pack.length());
        } catch (RuntimeException | IOException e) {
            close();
            throw e;
        }
    }

    private static void checkAsset(Resources resources, long expectedSize) throws IOException {
        try (AssetFileDescriptor asset = resources.getAssets().openFd(ASSET)) {
            if (asset.getLength() != expectedSize) throw new IOException("Unexpected Godot preview asset");
        }
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        if (activityResources != appResources) activityResources.removeLoaders(loader);
        appResources.removeLoaders(loader);
        loader.removeProvider(provider);
        provider.close();
    }
}
