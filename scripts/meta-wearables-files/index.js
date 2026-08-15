"use strict";
Object.defineProperty(exports, "__esModule", { value: true });
exports.MockDeviceKitInfo = void 0;
exports.initialize = initialize;
exports.isDeviceConnected = isDeviceConnected;
exports.getDeviceInfo = getDeviceInfo;
exports.connectDevice = connectDevice;
exports.disconnectDevice = disconnectDevice;
exports.capturePhoto = capturePhoto;
exports.startVideoRecording = startVideoRecording;
exports.stopVideoRecording = stopVideoRecording;
exports.isRecording = isRecording;
exports.requestMicrophonePermission = requestMicrophonePermission;
exports.requestCameraPermission = requestCameraPermission;
exports.addConnectionListener = addConnectionListener;
exports.addRecordingListener = addRecordingListener;
exports.startAudioStream = startAudioStream;
exports.stopAudioStream = stopAudioStream;
exports.playAudioChunk = playAudioChunk;
exports.stopAudioPlayback = stopAudioPlayback;
exports.setAudioRoute = setAudioRoute;
exports.startVideoStream = startVideoStream;
exports.stopVideoStream = stopVideoStream;
exports.addListener = addListener;
const expo_modules_core_1 = require("expo-modules-core");
const MetaWearablesModule = (0, expo_modules_core_1.requireNativeModule)('ExpoMetaWearables');
async function initialize(config) {
    return await MetaWearablesModule.initialize();
}
async function isDeviceConnected() {
    return await MetaWearablesModule.isDeviceConnected();
}
async function getDeviceInfo() {
    return await MetaWearablesModule.getDeviceInfo();
}
async function connectDevice() {
    return await MetaWearablesModule.connectDevice();
}
async function disconnectDevice() {
    return await MetaWearablesModule.disconnectDevice();
}
async function capturePhoto(options) {
    return await MetaWearablesModule.capturePhoto(options || {});
}
async function startVideoRecording(options) {
    return await MetaWearablesModule.startVideoRecording(options || {});
}
async function stopVideoRecording() {
    return await MetaWearablesModule.stopVideoRecording();
}
async function isRecording() {
    return await MetaWearablesModule.isRecording();
}
async function requestMicrophonePermission() {
    return await MetaWearablesModule.requestMicrophonePermission();
}
async function requestCameraPermission() {
    return await MetaWearablesModule.requestCameraPermission();
}
function addConnectionListener(listener) {
    return MetaWearablesModule.addListener('onConnectionChange', listener);
}
function addRecordingListener(listener) {
    return MetaWearablesModule.addListener('onRecordingChange', listener);
}
async function startAudioStream(config) {
    return await MetaWearablesModule.startAudioStream(config);
}
async function stopAudioStream() {
    return await MetaWearablesModule.stopAudioStream();
}
async function playAudioChunk(base64Data) {
    return await MetaWearablesModule.playAudioChunk(base64Data);
}
async function stopAudioPlayback() {
    return await MetaWearablesModule.stopAudioPlayback();
}
async function setAudioRoute(useBluetooth) {
    return await MetaWearablesModule.setAudioRoute(useBluetooth);
}
async function startVideoStream(options) {
    return await MetaWearablesModule.startVideoStream(options || {});
}
async function stopVideoStream() {
    return await MetaWearablesModule.stopVideoStream();
}
function addListener(eventName, listener) {
    return MetaWearablesModule.addListener(eventName, listener);
}
var MockDeviceKit_1 = require("./components/MockDeviceKit");
Object.defineProperty(exports, "MockDeviceKitInfo", { enumerable: true, get: function () { return MockDeviceKit_1.MockDeviceKitInfo; } });
exports.default = {
    initialize,
    isDeviceConnected,
    getDeviceInfo,
    connectDevice,
    disconnectDevice,
    capturePhoto,
    startVideoRecording,
    stopVideoRecording,
    isRecording,
    requestMicrophonePermission,
    requestCameraPermission,
    addConnectionListener,
    addRecordingListener,
    startAudioStream,
    stopAudioStream,
    playAudioChunk,
    stopAudioPlayback,
    setAudioRoute,
    startVideoStream,
    stopVideoStream,
    addListener,
};
