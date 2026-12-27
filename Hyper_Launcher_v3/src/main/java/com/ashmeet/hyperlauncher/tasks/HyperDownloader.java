package com.ashmeet.hyperbackend.tasks;

import static com.ashmeet.hyperlauncher.activity.HyperApplication.sExecutorService;

import android.content.res.AssetManager;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.ashmeet.hyperlauncher.screens.settings.preferences.LauncherPreferences;
import com.google.gson.JsonParseException;
import com.ashmeet.hyperlauncher.tracker.TrackerLayout;

import net.ashmeet.hyperlauncher.R;
import com.ashmeet.hyperlauncher.utils.Architecture;
import com.ashmeet.hyperbackend.JAssetInfo;
import com.ashmeet.hyperbackend.JAssets;
import com.ashmeet.hyperbackend.JVersionList;
import com.ashmeet.hyperlauncher.utils.JavaRuntimeUtil;
import com.ashmeet.hyperlauncher.utils.HyperUtils;
import com.ashmeet.hyperlauncher.downloader.Downloader;
import com.ashmeet.hyperlauncher.downloader.TaskMetadata;
import com.ashmeet.hyperlauncher.mirrors.DownloadMirror;
import com.ashmeet.hyperlauncher.mirrors.MirrorTamperedException;
import com.ashmeet.hyperlauncher.utils.DownloadUtils;
import com.ashmeet.hyperlauncher.utils.FileUtils;
import com.ashmeet.hyperlauncher.utils.JSONUtils;
import com.ashmeet.hyperlauncher.utils.MavenNameUtils;
import com.ashmeet.hyperlauncher.utils.jre.RuntimeSelectionException;
import com.ashmeet.hyperbackend.value.ClientInfo;
import com.ashmeet.hyperbackend.value.DependentLibrary;
import com.ashmeet.hyperbackend.value.LibraryArtifact;
import com.ashmeet.hyperbackend.value.LibrarySubstitution;
import com.ashmeet.hyperbackend.value.HyperRule;
import com.ashmeet.hyperbackend.value.NativeLibraryExtractable;
import com.ashmeet.hyperbackend.value.SubstitutionMap;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Future;

public class HyperDownloader extends Downloader {

    public static final String MC_RES = "https://resources.download.minecraft.net/";

    private final String mNativeName = "android-"+Architecture.archAsString(Architecture.getDeviceArchitecture());

    private static Future<SubstitutionMap> sSubstitutionMapFuture;

    private ArrayList<TaskMetadata> mScheduledDownloadTasks;
    private ArrayList<NativeLibraryExtractable> mDeclaredNatives;
    private LinkedHashMap<String, DependentLibrary> mAllLibraries;
    private LinkedHashSet<File> mClassPath;
    private SubstitutionMap mSubstitutionMap;

    private File mSourceJarFile;
    private File mTargetJarFile;

    public HyperDownloader() {
        super(TrackerLayout.DOWNLOAD_GAME);
    }

    public static void prepareSubstitutionMap(AssetManager assetManager) {
        sSubstitutionMapFuture = sExecutorService.submit(()->{
            try (InputStream stream = assetManager.open("substitutions.json")) {
                return JSONUtils.readFromStream(stream, SubstitutionMap.class);
            }
        });
    }


    public void start(@Nullable AssetManager assetManager, @Nullable JVersionList.Version version,
                      @NonNull String realVersion,
                      @NonNull HyperExtras.DoneListener listener) {
        sExecutorService.execute(() -> {
            try {
                downloadGame(assetManager, version, realVersion);
                listener.onDownloadDone(mClassPath.toArray(new File[0]));
            } catch(JsonParseException e) {
                listener.onDownloadFailed(e);
            } catch(RuntimeException e) {
                throw e;
            } catch (Exception e) {
                listener.onDownloadFailed(e);
            }
            TrackerLayout.clearTracker(TrackerLayout.DOWNLOAD_GAME);
        });
    }


    private void downloadGame(AssetManager assetManager, JVersionList.Version verInfo, String versionName) throws Exception {


        TrackerLayout.setTracker(TrackerLayout.DOWNLOAD_GAME, 0, R.string.newdl_starting);

        mTargetJarFile = createGameJarPath(versionName);
        mScheduledDownloadTasks = new ArrayList<>();
        mDeclaredNatives = new ArrayList<>();
        mAllLibraries = new LinkedHashMap<>();

        if(sSubstitutionMapFuture == null) throw new RuntimeException("SubstitutionMap not prepared");
        mSubstitutionMap = sSubstitutionMapFuture.get();

        downloadAndProcessMetadata(assetManager, verInfo, versionName);

        int downloadLibCount = mAllLibraries.size();
        mClassPath = new LinkedHashSet<>(downloadLibCount);
        growDownloadList(downloadLibCount);
        for(DependentLibrary dependentLibrary : mAllLibraries.values()) {

            if(dependentLibrary.name.startsWith("net.java.dev.jna:jna:") && !dependentLibrary.replaced) {
                scheduleAarDownload(toVanillaName(dependentLibrary.name));
            }

            if(dependentLibrary.downloads != null) processLibraryWithDownloads(dependentLibrary);
            else processRawLibrary(dependentLibrary);
        }

        mAllLibraries.clear();
        mClassPath.add(mTargetJarFile);

        runDownloads(mScheduledDownloadTasks);

        mScheduledDownloadTasks.clear();
        mScheduledDownloadTasks = null;

        ensureJarFileCopy();
        extractNatives(versionName);

        mDeclaredNatives.clear();
        mDeclaredNatives = null;
    }

    public static File createGameJsonPath(String versionId) {
        return new File(HyperUtils.DIR_HOME_VERSION, versionId + File.separator + versionId + ".json");
    }

    public static File createGameJarPath(String versionId) {
        return new File(HyperUtils.DIR_HOME_VERSION, versionId + File.separator + versionId + ".jar");
    }


    private void ensureJarFileCopy() throws IOException {
        if(mSourceJarFile == null) return;
        if(mSourceJarFile.equals(mTargetJarFile)) return;
        if(mTargetJarFile.exists()) return;
        FileUtils.ensureParentDirectory(mTargetJarFile);
        Log.i("NewMCDownloader", "Copying " + mSourceJarFile.getName() + " to "+mTargetJarFile.getAbsolutePath());
        org.apache.commons.io.FileUtils.copyFile(mSourceJarFile, mTargetJarFile, false);
    }

    private void extractNatives(String versionName) throws IOException {
        if(mDeclaredNatives.isEmpty()) return;
        int totalCount = mDeclaredNatives.size();

        TrackerLayout.setTracker(TrackerLayout.DOWNLOAD_GAME, 0,
                R.string.newdl_extracting_native_libraries, 0, totalCount);

        File targetDirectory = new File(HyperUtils.DIR_CACHE, "natives/"+versionName);
        FileUtils.ensureDirectory(targetDirectory);
        NativesExtractor nativesExtractor = new NativesExtractor(targetDirectory);
        int extractedCount = 0;
        for(NativeLibraryExtractable extractable : mDeclaredNatives) {
            if(extractable.extractInfo == null) nativesExtractor.extractFromAar(extractable.path);
            else nativesExtractor.extractMoJson(extractable.path, extractable.extractInfo);
            extractedCount++;
            TrackerLayout.setTracker(TrackerLayout.DOWNLOAD_GAME, extractedCount * 100 / totalCount,
                    R.string.newdl_extracting_native_libraries, extractedCount, totalCount);
        }
    }

    private File downloadGameJson(JVersionList.Version verInfo) throws IOException, MirrorTamperedException {
        File targetFile = createGameJsonPath(verInfo.id);
        if(verInfo.sha1 == null && targetFile.canRead() && targetFile.isFile())
            return targetFile;
        FileUtils.ensureParentDirectory(targetFile);
        try {
            DownloadUtils.ensureSha1(targetFile, LauncherPreferences.PREF_VERIFY_MANIFEST ? verInfo.sha1 : null, () -> {
                TrackerLayout.setTracker(TrackerLayout.DOWNLOAD_GAME, 0,
                        R.string.newdl_downloading_metadata, targetFile.getName());
                DownloadMirror.downloadFileMirrored(DownloadMirror.DOWNLOAD_CLASS_METADATA, verInfo.url, targetFile);
                return null;
            });
        }catch (DownloadUtils.SHA1VerificationException e) {
            if(DownloadMirror.isMirrored()) throw new MirrorTamperedException();
            else throw e;
        }
        return targetFile;
    }

    private JAssets downloadAssetsIndex(JVersionList.Version verInfo) throws IOException{
        JVersionList.AssetIndex assetIndex = verInfo.assetIndex;
        if(assetIndex == null || verInfo.assets == null) return null;
        File targetFile = new File(HyperUtils.ASSETS_PATH, "indexes"+ File.separator + verInfo.assets + ".json");
        FileUtils.ensureParentDirectory(targetFile);
        DownloadUtils.ensureSha1(targetFile, assetIndex.sha1, ()-> {
            TrackerLayout.setTracker(TrackerLayout.DOWNLOAD_GAME, 0,
                    R.string.newdl_downloading_metadata, targetFile.getName());
            DownloadMirror.downloadFileMirrored(DownloadMirror.DOWNLOAD_CLASS_METADATA, assetIndex.url, targetFile);
            return null;
        });
        return HyperUtils.GLOBAL_GSON.fromJson(HyperUtils.read(targetFile), JAssets.class);
    }

    private ClientInfo getClientInfo(JVersionList.Version verInfo) {
        Map<String, ClientInfo> downloads = verInfo.downloads;
        if(downloads == null) return null;
        return downloads.get("client");
    }


    private void downloadAndProcessMetadata(AssetManager assetManager, JVersionList.Version verInfo, String versionName) throws IOException, MirrorTamperedException, RuntimeSelectionException, JsonParseException {
        File versionJsonFile;
        if(verInfo != null) versionJsonFile = downloadGameJson(verInfo);
        else versionJsonFile = createGameJsonPath(versionName);
        if(versionJsonFile.canRead()) {
            verInfo = JSONUtils.readFromFile(versionJsonFile, JVersionList.Version.class);
            if(verInfo == null) throw new IOException("Deserialized json is null. Contact developer.");
        } else {
            throw new IOException("Unable to read Version JSON for version " + versionName);
        }

        if(assetManager != null)
            JavaRuntimeUtil.installNewJreIfNeeded(assetManager, verInfo);

        if(HyperUtils.isValidString(verInfo.inheritsFrom)) {
            JVersionList.Version inheritedVersion = HyperExtras.getListedVersion(verInfo.inheritsFrom);

            downloadAndProcessMetadata(assetManager, inheritedVersion, verInfo.inheritsFrom);
        }

        JAssets assets = downloadAssetsIndex(verInfo);
        if(assets != null) scheduleAssetDownloads(assets);

        ClientInfo clientInfo = getClientInfo(verInfo);
        if(clientInfo != null) scheduleGameJarDownload(clientInfo, versionName);

        if(verInfo.libraries != null) scheduleLibraryDownloads(verInfo.libraries);

        if(verInfo.logging != null) scheduleLoggingAssetDownloadIfNeeded(verInfo.logging);
    }

    private void growDownloadList(int addedElementCount) {
        mScheduledDownloadTasks.ensureCapacity(mScheduledDownloadTasks.size() + addedElementCount);
    }

    private void scheduleDownload(File targetFile, int downloadClass, String url, String sha1,
                                  long size) throws IOException {
        FileUtils.ensureParentDirectory(targetFile);
        if(!HyperUtils.isValidString(sha1)) sha1 = null;
        URL urlObject = null;
        if(HyperUtils.isValidString(url)) urlObject = new URL(url);
        TaskMetadata taskMetadata = new TaskMetadata(targetFile, urlObject, size, sha1, downloadClass);
        mScheduledDownloadTasks.add(taskMetadata);
    }


    private void scheduleAarDownload(String name) throws IOException {
        String path = MavenNameUtils.mavenNameToAarPath(name);
        String downloadUrl = HyperUtils.MAVEN_CENTRAL + path;
        File targetPath = new File(HyperUtils.DIR_HOME_LIBRARY, path);
        mDeclaredNatives.add(new NativeLibraryExtractable(targetPath, null));
        scheduleDownload(targetPath, DownloadMirror.DOWNLOAD_CLASS_LIBRARIES, downloadUrl, null, -1);
    }

    private static String toVanillaName(String name) {
        int suffixIndex = name.indexOf("-mojang");
        if (suffixIndex == -1) return name;
        String[] parts = name.split(":");
        if (parts.length >= 3) {
            int suffix = parts[2].indexOf("-mojang");
            if (suffix != -1) {
                parts[2] = parts[2].substring(0, suffix);
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < parts.length; i++) {
                    if (i > 0) sb.append(':');
                    sb.append(parts[i]);
                }
                return sb.toString();
            }
        }
        return name;
    }

    private void submitBareLibrary(String path, String baseUrl) throws IOException {
        File artifactPath = new File(HyperUtils.DIR_HOME_LIBRARY, path);
        if(!mClassPath.add(artifactPath)) {
            Log.w("Downloader", "Repeated classpath entry "+ path +" skipped");
            return;
        }
        scheduleDownload(artifactPath,
                DownloadMirror.DOWNLOAD_CLASS_LIBRARIES,
                baseUrl + path, null, -1
        );
    }

    private File submitArtifact(LibraryArtifact artifact, String subPath) throws IOException {
        File artifactPath = new File(HyperUtils.DIR_HOME_LIBRARY, subPath);
        if(!mClassPath.add(artifactPath)) {
            Log.w("MoJsonDownloader", "Repeated classpath entry " + artifact.path +" skipped");
            return null;
        }
        scheduleDownload(artifactPath,
                DownloadMirror.DOWNLOAD_CLASS_LIBRARIES,
                artifact.url, artifact.sha1, artifact.size
        );

        return artifactPath;
    }

    private static boolean canIgnoreNatives(String libName) {
        return libName.startsWith("com.mojang:text2speech");
    }

    private void processNatives(DependentLibrary library) throws IOException {
        String libraryClassifier = library.natives.get(mNativeName);
        if(libraryClassifier == null) {
            boolean canIgnore = canIgnoreNatives(library.name);
            if(!canIgnore) throw new IOException("library "+library.name +" does not include native "+mNativeName);
            Log.i("Downloader", "Library "+library.name + " doesn't have an "+mNativeName+" natives-classifier (skipped)");
            return;
        }

        LibraryArtifact artifact = library.downloads.classifiers.get(libraryClassifier);
        if(artifact == null) throw new IOException("library "+library.name +" is missing required classifier "+ libraryClassifier);

        String subPath = artifact.path;
        if(subPath == null) subPath = MavenNameUtils.mavenNameToPath(library.name, libraryClassifier);

        File artifactPath = submitArtifact(artifact, subPath);
        if(library.extract != null && artifactPath != null) {
            mDeclaredNatives.add(new NativeLibraryExtractable(artifactPath, library.extract));
        }
    }

    private void processLibraryWithDownloads(DependentLibrary library) throws IOException {
        DependentLibrary.LibraryDownloads downloads = library.downloads;
        if(downloads.artifact != null) {

            String subPath = downloads.artifact.path;
            if(subPath == null) subPath = MavenNameUtils.mavenNameToPath(library.name);

            submitArtifact(downloads.artifact, subPath);
        }
        if(library.natives != null && downloads.classifiers != null) processNatives(library);
    }

    private void processRawLibrary(DependentLibrary library) throws IOException{
        String path = MavenNameUtils.mavenNameToPath(library.name);
        String baseUrl = library.url;
        if(baseUrl != null) baseUrl = baseUrl.replace("http://","https://");
        else baseUrl = "https://libraries.minecraft.net/";
        submitBareLibrary(path, baseUrl);
    }

    private void scheduleLibraryDownloads(DependentLibrary[] dependentLibraries) {
        HyperUtils.preProcessLibraries(dependentLibraries);
        for(DependentLibrary dependentLibrary : dependentLibraries) {
            if(dependentLibrary.rules != null) {
                String ruleSetAction = HyperRule.ruleSetCheck(dependentLibrary.rules);
                if(ruleSetAction == null || !ruleSetAction.equals("allow")) continue;
            }

            LibrarySubstitution substitution = mSubstitutionMap.findSubstitution(dependentLibrary.name);
            if(substitution != null) {
                if(substitution.skip) continue;
                dependentLibrary = substitution;
            }

            String libraryTrimmedName = MavenNameUtils.mavenBaseName(dependentLibrary.name);

            mAllLibraries.remove(libraryTrimmedName);
            mAllLibraries.put(libraryTrimmedName, dependentLibrary);
        }
    }

    private void scheduleAssetDownloads(JAssets assets) throws IOException {
        Map<String, JAssetInfo> assetObjects = assets.objects;
        if(assetObjects == null) return;
        Set<String> assetNames = assetObjects.keySet();
        growDownloadList(assetNames.size());
        for(String asset : assetNames) {
            JAssetInfo assetInfo = assetObjects.get(asset);
            if(assetInfo == null || assetInfo.hash == null) continue;
            File targetFile;
            String hashedPath = assetInfo.hash.substring(0, 2) + File.separator + assetInfo.hash;
            String basePath = assets.mapToResources ? HyperUtils.OBSOLETE_RESOURCES_PATH : HyperUtils.ASSETS_PATH;
            if(assets.virtual || assets.mapToResources) {
                targetFile = new File(basePath, asset);
            } else {
                targetFile = new File(basePath, "objects" + File.separator + hashedPath);
            }
            scheduleDownload(targetFile,
                    DownloadMirror.DOWNLOAD_CLASS_ASSETS,
                    MC_RES + hashedPath,
                    assetInfo.hash,
                    assetInfo.size);
        }
    }

    private void scheduleLoggingAssetDownloadIfNeeded(JVersionList.LoggingConfig loggingConfig) throws IOException {
        if(loggingConfig.client == null || loggingConfig.client.file == null) return;
        JVersionList.FileProperties loggingFileProperties = loggingConfig.client.file;
        File internalLoggingConfig = new File(HyperUtils.DIR_DATA + File.separator + "security",
                loggingFileProperties.id.replace("client", "log4j-rce-patch"));
        if(internalLoggingConfig.exists()) return;
        File destination = new File(HyperUtils.DIR_GAME_NEW, loggingFileProperties.id);
        scheduleDownload(destination,
                DownloadMirror.DOWNLOAD_CLASS_LIBRARIES,
                loggingFileProperties.url,
                loggingFileProperties.sha1,
                loggingFileProperties.size
        );
    }

    private void scheduleGameJarDownload(ClientInfo clientInfo, String versionName) throws IOException {
        File clientJar = createGameJarPath(versionName);
        growDownloadList(1);
        scheduleDownload(clientJar,
                DownloadMirror.DOWNLOAD_CLASS_LIBRARIES,
                clientInfo.url,
                clientInfo.sha1,
                clientInfo.size
        );

        mSourceJarFile = clientJar;
    }
}
