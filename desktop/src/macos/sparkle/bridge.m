#import <Cocoa/Cocoa.h>
#import <Sparkle/Sparkle.h>
#import <jni.h>

static SPUStandardUpdaterController *controller;

JNIEXPORT void JNICALL Java_com_krillsson_monitee_desktop_update_SparkleBridge_showUpdate(JNIEnv *env, jobject bridge) {
    dispatch_async(dispatch_get_main_queue(), ^{
        if (controller == nil) {
            controller = [[SPUStandardUpdaterController alloc] initWithStartingUpdater:YES updaterDelegate:nil userDriverDelegate:nil];
        }
        [controller checkForUpdates:nil];
    });
}
