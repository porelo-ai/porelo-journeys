package org.fuin.porelo.journeys;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Function;
import org.fuin.provewalk.core.Bindings;
import org.fuin.provewalk.core.ModuleCatalog;
import org.fuin.provewalk.core.Presentation;
import org.fuin.provewalk.core.Project;
import org.fuin.provewalk.core.Timeline;
import org.fuin.provewalk.display.Viewer;
import org.fuin.provewalk.surface.cli.CommandLine;
import org.fuin.provewalk.surface.cli.VisibleTerminal;

/** Everything Provewalk needs for journeys through Porelo. */
public final class PoreloProject implements Project {

    /** The bare repository that plays the person's remote. */
    static final String ORIGIN = "origin";

    /** Where the person works on a repository. */
    static final String CHECKOUT = "checkout";

    /** The IDE's own files for a journey. */
    static final String IDE = "ide";

    /** What the IDE writes into a checkout. */
    static final String IDE_SETTINGS = "ide-settings";

    /** A file in the person's home directory. */
    static final String PRIVATE_FILE = "private-file";

    /** A repository in Porelo's project {@code default}, with its mirror at the gate. */
    static final String REPOSITORY = "repository";

    /** A task in Porelo's project {@code default}. */
    static final String TASK = "task";

    /** A checkout that Porelo has made of several repositories. */
    static final String NEW_CHECKOUT = "new-checkout";

    /** A repository at the forge that a run has made for itself. */
    static final String FORGE_REPOSITORY = "forge-repository";

    /** The profile of a browser and what its session leaves. */
    static final String BROWSER = "browser";

    /** What the window's session leaves. */
    static final String WINDOW = "window";

    /** A machine in the list of Porelo's window, by its name there. */
    static final String MACHINE = "machine";

    /** The keys of the server, as the reader has seen them. */
    static final String SERVER_KEYS = "server-keys";

    /** What the person's SSH and window have of the server, once its address is entered. */
    static final String SERVER = "server";

    /** The program that answers in place of a real model, and what the account has for it. */
    static final String SIMULATED_MODEL = "simulated-model";

    /** A project with stories to plan, in this account and at the forge. */
    static final String PLANNED_PROJECT = "planned-project";

    /** A story or an issue that a run has made at the forge. */
    static final String PLANNED_ISSUE = "planned-issue";

    /** A token for a forge that Porelo has as the person's. */
    static final String FORGE_TOKEN = "forge-token";

    private static final String SSH = "ssh";

    /** An agent can end its answer while its tests still run in the background. Then it commits and pushes by itself. */
    private static final Duration GATE_LIMIT = Duration.ofMinutes(5);

    /** The forge shows something new after about a second. The rest is for a PC that is busy. */
    private static final Duration FORGE_LIMIT = Duration.ofSeconds(30);

    /** The planner stopped a silent task up to five minutes after the release of its plan. The rest is for a slow machine. */
    private static final Duration STOP_LIMIT = Duration.ofMinutes(10);

    private final Workstation workstation;

    private final Example example;

    private final Installer installer;

    private final IdeProgram ide;

    private final WindowProgram window;

    private final BrowserProgram browser;

    private final Duration gateLimit;

    private final Forge forge;

    private final Duration forgeLimit;

    private final String ssh;

    private final SimulatedModel model;

    private final PlanBoard board;

    private final Planner planner;

    private final Duration stopLimit;

    /** Uses the account this process runs in. */
    public PoreloProject() {
        this(Workstation.current(), Example.UTILS4J, Installer.APT, GATE_LIMIT, SimulatedModel.chosen(System.getenv()));
    }

    PoreloProject(Workstation workstation, Example example, Installer installer) {
        this(workstation, example, installer, GATE_LIMIT);
    }

    /** Uses the programs of the workstation, and waits as long as given for what an agent pushes. */
    PoreloProject(Workstation workstation, Example example, Installer installer, Duration gateLimit) {
        this(workstation, example, installer, gateLimit, false);
    }

    /** As above, and lets the simulated model answer the agents if that is chosen. */
    PoreloProject(Workstation workstation, Example example, Installer installer, Duration gateLimit, boolean simulated) {
        this(workstation, example, installer, IntelliJ.on(workstation), ControlTower.on(workstation), gateLimit,
                Firefox.on(workstation), Forge.of(workstation), FORGE_LIMIT, SSH, simulated,
                PlanBoard.from(System.getenv()), STOP_LIMIT);
    }

    PoreloProject(Workstation workstation, Example example, Installer installer, IdeProgram ide, WindowProgram window) {
        this(workstation, example, installer, ide, window, Firefox.on(workstation), Forge.of(workstation), FORGE_LIMIT);
    }

    PoreloProject(Workstation workstation, Example example, Installer installer, IdeProgram ide, WindowProgram window,
            BrowserProgram browser, Forge forge, Duration forgeLimit) {
        this(workstation, example, installer, ide, window, browser, forge, forgeLimit, false);
    }

    /** As above, and lets the simulated model answer the agents if that is chosen. */
    PoreloProject(Workstation workstation, Example example, Installer installer, IdeProgram ide, WindowProgram window,
            BrowserProgram browser, Forge forge, Duration forgeLimit, boolean simulated) {
        this(workstation, example, installer, ide, window, GATE_LIMIT, browser, forge, forgeLimit, SSH, simulated,
                PlanBoard.from(System.getenv()), STOP_LIMIT);
    }

    /** Reaches the server with the given program {@code ssh}. */
    PoreloProject(Workstation workstation, WindowProgram window, String ssh) {
        this(workstation, Example.UTILS4J, Installer.APT, IntelliJ.on(workstation), window, GATE_LIMIT,
                Firefox.on(workstation), Forge.of(workstation), FORGE_LIMIT, ssh, false,
                PlanBoard.from(System.getenv()), STOP_LIMIT);
    }

    /** Plans stories of the given GitHub project with the simulated model, and waits as long as given for a stop. */
    PoreloProject(Workstation workstation, WindowProgram window, PlanBoard board, Duration stopLimit) {
        this(workstation, Example.UTILS4J, Installer.APT, IntelliJ.on(workstation), window, GATE_LIMIT,
                Firefox.on(workstation), Forge.of(workstation), FORGE_LIMIT, SSH, true, board, stopLimit);
    }

    private PoreloProject(Workstation workstation, Example example, Installer installer, IdeProgram ide,
            WindowProgram window, Duration gateLimit, BrowserProgram browser, Forge forge, Duration forgeLimit, String ssh,
            boolean simulated, PlanBoard board, Duration stopLimit) {
        this.board = board;
        this.planner = new Planner(workstation);
        this.stopLimit = stopLimit;
        this.model = new SimulatedModel(workstation, simulated);
        this.forge = forge;
        this.forgeLimit = forgeLimit;
        this.ssh = ssh;
        this.gateLimit = gateLimit;
        this.ide = ide;
        this.window = window;
        this.browser = browser;
        this.workstation = workstation;
        this.example = example;
        this.installer = installer;
    }

    @Override
    public ModuleCatalog modules() {
        return ModuleCatalog.of(
                new PcWithoutPorelo(workstation),
                new AddPackageSource(workstation),
                new InstallPorelo(),
                new SetUpAccount(workstation),
                new CheckPc(),
                new TakeSignInOver(),
                new EnvironmentIsReady(),
                new ExistingRepository(workstation, example),
                new PrivateFile(workstation),
                new OpenConsole(workstation, example),
                new AskAgent(),
                new PrivateFileIsOutOfReach(workstation),
                new LeaveConsole(),
                new StartUnattended(workstation, example),
                new FollowLog(),
                new ChangeWaitsAtGate(workstation, example, gateLimit),
                new LookAtSetup(workstation, example),
                new OpenProject(workstation, ide),
                new OpenReview(workstation, example),
                new ApproveChange(workstation, example),
                new LookAtBranch(workstation),
                new ChangeIsOnBranch(workstation),
                new OpenWindow(window),
                new BeginTask(),
                new ChooseRepositories(),
                new NameCheckout(workstation),
                new StartInWindow(),
                new TaskRuns(workstation),
                new ListTasks(),
                new LookAtSubtrees(workstation),
                new LookAtTasks(),
                new LookAtMachines(),
                new SeeWaitingChange(workstation),
                new OpenPullRequest(workstation, forgeLimit),
                new ChooseCheckout(),
                new ChoosePullRequest(),
                new LetAgentReview(workstation, forgeLimit),
                new ReadHeldComments(workstation),
                new RewordComment(workstation),
                new ReleaseComment(workstation, forgeLimit),
                new RefuseComment(workstation),
                new LookAtComment(workstation, browser),
                new MergeRepair(workstation, forgeLimit),
                new PushRepair(workstation, forgeLimit),
                new LookAtConversation(workstation),
                new LookAtRepair(workstation),
                new PullRequestIsReviewed(workstation),
                new NewServer(workstation, window),
                new KeyIsOnServer(workstation),
                new SuggestServer(),
                new EnterAddress(workstation),
                new CompareKey(),
                new UseServerAlone(),
                new ChooseForServer(),
                new ReadServerSetup(),
                new InstallOnServer(),
                new CreateServerVault(window),
                new ServerIsReady(),
                new TakePoreloOff(workstation),
                new StoriesAreUnplanned(workstation, board),
                new MakePlan(),
                new AnalyzePlan(),
                new AcceptAnalysis(),
                new ReleasePlan(),
                new DeputyStopsTask(stopLimit),
                new WorkIsNotStopped(stopLimit),
                new SeeStoppedTask(),
                new ReadPlanReport());
    }

    @Override
    public Bindings bindings() {
        return bindings(CommandLine::recordedIn, Viewer.NOBODY);
    }

    @Override
    public Optional<Presentation> presentation() {
        return Optional.of(presentation(VisibleTerminal.ofThisProcess(workstation.home(), VisibleTerminal.Pace.VIEWER),
                Viewer.of(System.out, workstation.cache().resolve("screen.mkv"), Duration.ofMillis(700), Duration.ofSeconds(4))));
    }

    Presentation presentation(VisibleTerminal terminal, Viewer viewer) {
        return new Presentation(bindings(timeline -> CommandLine.recordedIn(timeline).visibleIn(terminal), viewer),
                new Scenes(terminal, workstation));
    }

    private Bindings bindings(Function<Timeline, CommandLine> commandLine, Viewer viewer) {
        final Git git = new Git();
        final Cleanup cleanup = new Cleanup(workstation, new Porelo(workstation), forge, board, planner);
        return Bindings.builder()
                .reader(Porelo.class, new Porelo(workstation))
                .reader(Pc.class, new Pc(workstation, installer))
                .reader(Git.class, git)
                .reader(Forge.class, forge)
                .reader(Planner.class, planner)
                .reader(PlanBoard.class, board)
                .reader(Setup.class, new Setup())
                .reader(SimulatedModel.class, model)
                .reader(ModelTraffic.class, new ModelTraffic(workstation, model))
                .reader(Gate.class, new Gate(workstation, git, model))
                .reader(Server.class, new Server(workstation, ssh))
                .reader(TaskContainer.class, new TaskContainer(workstation, model))
                .surface("cli", TaskSurface.class, timeline -> new CliTasks(commandLine.apply(timeline), workstation, model))
                .surface("cli", InstallationSurface.class,
                        timeline -> new CliInstallation(commandLine.apply(timeline), workstation, installer))
                .surface("ide", ReviewSurface.class, timeline -> new IdeReview(ide, timeline, viewer))
                .surface("window", WindowSurface.class, timeline -> new WindowTasks(window, timeline, viewer.at("window"), model))
                .surface("browser", BrowserSurface.class,
                        timeline -> new BrowserPages(browser, timeline, viewer.at("browser")))
                .cleaner(SIMULATED_MODEL, model::stop)
                .cleaner(PLANNED_PROJECT, cleanup::removePlannedProject)
                .cleaner(PLANNED_ISSUE, cleanup::removeIssue)
                .cleaner(FORGE_TOKEN, cleanup::removeForgeToken)
                .cleaner(BROWSER, name -> cleanup.removeBrowser())
                .cleaner(IDE, name -> cleanup.removeIde())
                .cleaner(IDE_SETTINGS, cleanup::removeIdeSettings)
                .cleaner(ORIGIN, cleanup::removeOrigin)
                .cleaner(PRIVATE_FILE, cleanup::removePrivateFile)
                .cleaner(CHECKOUT, cleanup::removeCheckout)
                .cleaner(NEW_CHECKOUT, cleanup::removeNewCheckout)
                .cleaner(MACHINE, cleanup::removeMachine)
                .cleaner(SERVER_KEYS, name -> cleanup.removeServerKeys())
                .cleaner(SERVER, name -> cleanup.forgetServer())
                .cleaner(WINDOW, name -> cleanup.removeWindow())
                .cleaner(FORGE_REPOSITORY, cleanup::removeForgeRepository)
                .cleaner(REPOSITORY, cleanup::removeRepository)
                .cleaner(TASK, cleanup::removeTask)
                .build();
    }
}
