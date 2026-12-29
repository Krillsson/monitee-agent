import Foundation
import ServiceManagement

let label = "com.krillsson.monitee.agent"
let appHome = "/Library/Application Support/Monitee Agent"
let logDir = "/Library/Logs/monitee-agent"
let agentDir = Bundle.main.bundleURL.appendingPathComponent("Contents/Resources/agent")
let daemon = SMAppService.daemon(plistName: "\(label).plist")
let approvalHint = "Allow Monitee Agent under Login Items in System Settings, then start it again"

func name(of status: SMAppService.Status) -> String {
    switch status {
    case .notRegistered: return "not-registered"
    case .enabled: return "enabled"
    case .requiresApproval: return "requires-approval"
    case .notFound: return "not-found"
    @unknown default: return "unknown"
    }
}

func fail(_ message: String) -> Never {
    FileHandle.standardError.write(Data((message + "\n").utf8))
    exit(1)
}

func register(_ service: SMAppService) -> Never {
    do {
        try service.register()
    } catch {
        if service.status != .requiresApproval {
            fail(error.localizedDescription)
        }
    }
    if service.status == .requiresApproval {
        SMAppService.openSystemSettingsLoginItems()
        fail(approvalHint)
    }
    print(name(of: service.status))
    exit(0)
}

func unregister(_ service: SMAppService) -> Never {
    do {
        try service.unregister()
    } catch {
        fail(error.localizedDescription)
    }
    print(name(of: service.status))
    exit(0)
}

func prepareAppHome() {
    let files = FileManager.default
    for directory in ["\(appHome)/config", "\(appHome)/data", logDir] {
        try? files.createDirectory(atPath: directory, withIntermediateDirectories: true)
    }
    chmod("\(appHome)/config", 0o700)
    chmod("\(appHome)/data", 0o700)
    let defaults = agentDir.appendingPathComponent("config")
    for file in (try? files.contentsOfDirectory(atPath: defaults.path)) ?? [] {
        let target = "\(appHome)/config/\(file)"
        if !files.fileExists(atPath: target) {
            try? files.copyItem(atPath: defaults.appendingPathComponent(file).path, toPath: target)
        }
    }
}

func runAgent() -> Never {
    prepareAppHome()
    let log = open("\(logDir)/launcher.log", O_WRONLY | O_CREAT | O_APPEND, 0o644)
    if log >= 0 {
        dup2(log, STDOUT_FILENO)
        dup2(log, STDERR_FILENO)
    }
    chdir(appHome)
    setenv("JAVA_HOME", Bundle.main.bundleURL.appendingPathComponent("Contents/runtime/Contents/Home").path, 1)
    let launcher = agentDir.appendingPathComponent("sysapi-launcher").path
    let arguments = ["/bin/sh", launcher, "--spring.config.location=classpath:/config/application.properties,optional:file:config/application.properties"]
    var cArguments = arguments.map { strdup($0) } + [nil]
    execv("/bin/sh", &cArguments)
    fail("Could not start \(launcher): \(String(cString: strerror(errno)))")
}

switch CommandLine.arguments.dropFirst().first {
case "status":
    print(name(of: daemon.status))
case "register":
    register(daemon)
case "unregister":
    unregister(daemon)
case "register-login-item":
    register(SMAppService.mainApp)
case "open-settings":
    SMAppService.openSystemSettingsLoginItems()
case "run-agent":
    runAgent()
default:
    fail("usage: monitee-agent-helper status | register | unregister | register-login-item | open-settings | run-agent")
}
