package com.acmemail.judah.battleship.ui.text;

import static com.acmemail.judah.battleship.StatusMessages.FAILURE;
import static com.acmemail.judah.battleship.StatusMessages.FALSE;
import static com.acmemail.judah.battleship.StatusMessages.HELP_END;
import static com.acmemail.judah.battleship.StatusMessages.INVALID_ARG;
import static com.acmemail.judah.battleship.StatusMessages.INVALID_ARG_COUNT;
import static com.acmemail.judah.battleship.StatusMessages.INVALID_COMMAND;
import static com.acmemail.judah.battleship.StatusMessages.NO;
import static com.acmemail.judah.battleship.StatusMessages.OFF;
import static com.acmemail.judah.battleship.StatusMessages.ON;
import static com.acmemail.judah.battleship.StatusMessages.SUCCESS;
import static com.acmemail.judah.battleship.StatusMessages.TEXT_PROMPT;
import static com.acmemail.judah.battleship.StatusMessages.TRUE;
import static com.acmemail.judah.battleship.StatusMessages.YES;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.io.Reader;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

import org.apache.commons.lang3.function.BooleanConsumer;

import com.acmemail.judah.battleship.Configurator;
import com.acmemail.judah.battleship.Result;
import com.acmemail.judah.battleship.artwork.text.TextGridParent;
import com.acmemail.judah.battleship.ui.GamePhaseTextParser;
import com.acmemail.judah.battleship.util.Command;
import com.acmemail.judah.battleship.util.LineWrapper;
import com.acmemail.judah.battleship.util.PrintStreamUtils;

/**
 * <ul>
 * <li>
 *      h, hit --
 *      Record a hit on an opponent at a given row/column address.
 *      The arguments are the name of the opponent,
 *      and the coordinates to attack.
 *      If there are only two players,
 *      the opponent name may be omitted.
 *      Examples:
<pre style="padding-left: 2em;">
hit,john,b3
hit,e7
h,paul,f2</pre>
 * </li>
 * <li>
 *      m, miss --
 *      Record a miss on an opponent's grid
 *      at a given row/column address.
 *      The arguments are the name of the opponent,
 *      and the coordinates to attack.
 *      If there are only two players,
 *      the opponent name may be omitted.
 *      Examples:
<pre style="padding-left: 2em;">
miss,john,b3
miss,e7
m,paul,f2</pre>
 *      Players may not attack themselves.
 *      The attack is assumed to be a miss.
 * </li>
 * <li>
 *      s, strike --
 *      Record a strike on the home grid.
 *      The argument is the coordinate pair to attack.
 *      Examples:
<pre style="padding-left: 2em;">
strike,c9
s,a10</pre>
 * </li>
 * <li>
 *      unstrike --
 *      This command is intended to reverse a previously
 *      (and, presumably, erroneously) executed strike command.
 *      The argument is the coordinate pair to un-strike.
 *      The cell at the given coordinates
 *      is explicitly set to unattacked.
 *      Example:
<pre style="padding-left: 2em;">
unstrike,c9</pre>
 * </li>
 * <li>
 *      unattack --
 *      This command is intended to reverse a previously
 *      (and, presumably, erroneously) executed hit or miss command.
 *      The arguments are the name of the opponent,
 *      and the coordinates to attack.
 *      If there are only two players,
 *      the opponent name may be omitted.
 *      Examples:
<pre style="padding-left: 2em;">
unattack,paul,c9
unattack,a1</pre>
 * </li>
 * <li>
 *      q, quit --
 *      Quit the game without finishing it.
 *      The operator will be prompted with 
 *      "Are you sure?"
 *      Any response beginning with 'y'
 *      will terminate the game;
 *      any other response will result
 *      in game continuation.
 * </li>
 * <li>
 *      q!, quit! --
 *      This is the same as quit,
 *      except the "Are you sure?" logic is skipped,
 *      and the game is abruptly terminated.
 * </li>
 * <li>
 *      go, game-over --
 *      Declare the game finished,
 *      and exit to post-processing.
 *      The operator will be prompted with 
 *      "Are you sure?"
 *      Any response beginning with 'y'
 *      will exit the game;
 *      any other response will result
 *      in game continuation.
 * </li>
 * <li>
 *      go!, game-over! --
 *      This is the same as game-over,
 *      except the "Are you sure?" logic is skipped,
 *      and the game is abruptly exited.
 * </li>
 * <li>
 *      u, undo -- 
 *      undo the last action;
 *      not applicable to {@code quit}
 *      or {@code game-over}.
 * </li>
 * <li>
 *      r, redo -- 
 *      redo the last action;
 *      not applicable to {@code quit}
 *      or {@code game-over}.
 * </li>
 * </ul>
 */
public class GamePhase implements TextPhase
{
    /** All the different ways the operator might say "on." */
    private static final List<String>   ON_ALIASES  = 
        Stream.of( ON, TRUE, YES, "1" )
            .map( String::toUpperCase ).toList();
    /** All the different ways the operator might say "off." */
    private static final List<String>   OFF_ALIASES = 
        Stream.of( OFF, FALSE, NO, "0" )
            .map( String::toUpperCase ).toList();
    /** The maximum length of a line when formatting the help message. */
    private static final int        lineLen     = 60;
    /** Paragraphs in the help message. */
    private static final String[]   helpGraphs  =   { 
        "This is the game's configuration phase. "
        + "In this phase you configure and deploy your fleet, "
        + "specifying the home square "
        + "and orientation of each ship. "
        + "Each task is performed by "
        + "entering a comma-separated list of a command "
        + "and its arguments, "
        + "one command per line. "
        + "For example, the command: ",
        
        HELP_END
    };
    
    /** List of lines in help message. */
    private static final List<String>   help    = List.of( helpGraphs );

    /** Destination for status and error output; defaults to stdout. */
    private final   PrintStream     outStream;

    /** Processor for the quit command; executed by text parser. */
    private final BiConsumer<Boolean,Result>      quitProc    = (b,r) -> {
        quit = true;
        really = b;
    };
    
    /** Processor for the game-over command; executed by text parser. */
    private final BiConsumer<Boolean,Result>      gameOverProc    = (b,r) -> {
        gameComplete = true;
        really = b;
    };
    
    /** 
     * Parser for most commands entered by operator, 
     * mostly commands that modify the grid state. 
     */
    private final GamePhaseTextParser    textParser;
    /** Source for command input; defaults to stdin. */
    private final   BufferedReader  consoleReader;
    /** Controls the grid display. */
    private final   TextGridParent  gridParent;
    
    /** True if the display is to be updated after every command. */
    private boolean                 autoUpdate;
    /** True if game is complete; see {@link #execLoop()}. */
    private boolean                 gameComplete;
    /** True if the configuration process is to be abandoned. */
    private boolean                 quit;
    /** If true, skips the "are you sure" prompt when terminating. */
    private boolean                 really;

    /**
     * Default constructor.
     * Creates a new instance
     * with the default input and output streams.
     * 
     * @see #GamePhase( Reader, PrintStream)
     */
    public GamePhase()
    {
        this( null, null );
    }

    /**
     * Constructor.
     * Create a new instance encapsulating the current grid configuration.
     * Allows the operator-input source and the output destination
     * to be supplied by the caller, for example by a test driver.
     * The source and destination may be null,
     * in which case stdin and stdout will be used.
     *
     * @param reader        source of operator input; may be null
     * @param outStream     destination for status and error output; may be null
     */
    public GamePhase(
        Reader      reader,
        PrintStream outStream
    )
    {
        Reader  actReader   = reader != null ?
            reader : new InputStreamReader( System.in );
        this.consoleReader  = actReader instanceof BufferedReader buffered ?
            buffered : new BufferedReader( actReader );
        this.outStream  = outStream != null ? outStream : System.out;
        textParser  = new GamePhaseTextParser( quitProc, gameOverProc, null );
        gridParent = new TextGridParent();
        Configurator.nextState();
    }

    /**
     * Public entry for starting the command processing loop.
     */
    public void exec()
    {
        showHelp();
        execLoop();
    }
    
    /**
     * Returns true if the process has been abandoned
     * because a quit command was encountered.
     */
    public boolean isQuit()
    {
        return quit;
    }
    
    /**
     * Execute a loop,
     * reading and executing commands
     * read from {@link #consoleReader}.
     * The loop terminates
     * when a quit, or game-over command is encountered.
     */
    private void execLoop()
    {
        gameComplete = false;
        quit = false;
        really = false;
        boolean done    = false;
        while ( !done )
        {
            showGrids( autoUpdate );
            PrintStreamUtils.printOut( outStream, TEXT_PROMPT );
            String      command = 
                PrintStreamUtils.readLine( consoleReader );
            execCommand( command );
            if ( quit )
            {
                if ( !really )
                    quit = areYouSure( "Quit" );
                done = quit;
            }
            else if ( gameComplete )
            {
                if ( !really )
                    gameComplete = areYouSure( "Setup complete" );
                done = gameComplete;
            }
        }
    }
    
    /**
     * Execute a command;
     * identification of the command is case-insensitive.
     * After execution,
     * the outcome is printed to {@code outstream},
     * including error messages collected
     * during command processing.
     * 
     * @param command   the command to execute
     */
    private void execCommand( String command )
    {
        Result      result      = new Result();
        result.setStatus( true );
        String[]    args        = split( command, result );
        String      workCommand = args[0].trim().toUpperCase();
        switch ( workCommand )
        {
        case "?", "H", "HELP"  -> showHelp();
        case "SHOW", "SHOW-GRID" -> showGrids( true );
        case "AUTO", "AUTO-UPDATE" -> autoUpdate( command, result );
        default -> textParser.execCommand( command, result );
        }
        PrintStreamUtils.printOut( outStream, workCommand + ": " );
        String          status  = result.getStatus() ? SUCCESS : FAILURE;
        List<String>    errors  = result.getMessages();
        PrintStreamUtils.writeOut( outStream, status );
        List<String>    errLines    = 
            errors.stream().map( "    "::concat ).toList();
        PrintStreamUtils.writeOut( outStream, errLines );
    }

    /**
     * Writes the help message to the designated output stream.
     */
    private void showHelp()
    {
        LineWrapper     wrapper     = new LineWrapper( lineLen, help );
        List<String>    wrappedList = wrapper.getWrappedList();
        PrintStreamUtils.writeOut( outStream, wrappedList );
    }
    
    /**
     * Sets the auto-update flag to true or false.
     * If the command is issued without an argument,
     * the flag is set to true.
     * If there is an argument,
     * it must be one of 
     * "on," "off," "true," "false," "1" (true), or "0" (false).
     * If the argument is invalid,
     * or there are two or more arguments,
     * the operation will fail.
     * 
     * @param command   the command
     * @param result    a container for storing the result
     */
    private void autoUpdate( String command, Result result )
    {
        String[]    args        = split( command, result );
        int         argCount    = args.length;
        if ( !result.getStatus() )
            ; // error message set by split
        else if ( argCount > 2 )
            result.addMessage( INVALID_ARG_COUNT, false );
        else
        {
            boolean test    = evalOffOrOn( args, result );
            if ( result.getStatus() )
            {
                AutoCommand auto    =
                    new AutoCommand( test, b -> autoUpdate = b, () -> autoUpdate );
                textParser.execCommand( auto );
            }
        }
    }
    
    /**
     * Examine an argument list representing a boolean, 
     * and determine whether it should be interpreted
     * as true or false:
     * a) if there's only one argument, the result is true;
     * b) if there is more than one argument,
     * the result is determined by comparing args[1]
     * to the tokens in {@link #ON_ALIASES} (true)
     * and {@link #OFF_ALIASES} (false).
     * If args[1] exists, and contains value other than
     * the on- and off-aliases,
     * an illegal argument results,
     * and the result object is updated accordingly.
     * Arguments after args[1] are ignored.
     * 
     * @param args      the arguments to examine
     * @param result    the result of the examination
     * 
     * @return  
     *      true, if args is valid and evaluates to true,
     *      otherwise false
     */
    private static boolean evalOffOrOn( String[] args, Result result )
    {
        boolean isOn    = true;
        if ( args.length > 1 )
        {
            String  token   = args[1].toUpperCase();
            if ( ON_ALIASES.contains( token ) )
                isOn = true;
            else if ( OFF_ALIASES.contains( token ) )
                isOn = false;
            else
                result.addMessage( INVALID_ARG, false );
        }
        return isOn;
    }

    /**
     * If {@code show} is true,
     * regenerate to the grids
     * and print them to the default output stream.
     * The purpose of the parameter
     * is to simplify use from both
     * {@link GamePhase#execLoop()} 
     * (update display only if autoUpdate is true}
     * and {@link #execCommand(String)}
     * (force regeneration of the grids).
     * 
     * @param show  true, if display is desired
     */
    private void showGrids( boolean show )
    {
        if ( show )
        {
            List<String>    lines   = gridParent.exec();
            PrintStreamUtils.writeOut( outStream, lines );
        }
    }
    
    /**
     * Prompt the operator with a yes/no "are you sure" message.
     * Read and interpret the operator's response:
     * return true if the string entered by the operator
     * starts with 'Y' or 'y,'
     * return false for anything else.
     * 
     * @param prompt    message to print before "are you sure?"
     * 
     * @return  true, if the operator replies "yes"
     */
    private boolean areYouSure( String prompt )
    {
        boolean result  = 
            PrintStreamUtils.areYouSure( prompt, consoleReader, outStream );
        return result;
    }

    /**
     * Splits a string into tokens,
     * using "," as a delimiter 
     * and ignoring spaces.
     * The following strings all split into: {@code [a,b]}
     * <ul>
     *      <li>{@code "a,b"}</li>
     *      <li>{@code "a , b"}</li>
     *      <li>{@code "   a   ,   b   "}</li>
     * </ul>
     * If toSplit is empty or blank,
     * a one element array containing the empty string will be returned,
     * and Result will remain unchanged.
     * If the operation fails,
     * a one element array containing the empty string will be returned,
     * and the Result container will be populated
     * with an INVALID_COMMAND error.
     *
     * @param toSplit   the string to be split
     * @param result    container to populate if operation fails
     *
     * @return  the array of strings resulting from the split
     */
    private String[] split( String toSplit, Result result )
    {
        String[]    tokens;
        if ( toSplit.isBlank() )
            tokens = new String[] { "" };
        else
        {
            tokens  = toSplit.split( "\\s*,\\s*");
            if ( tokens.length == 0 )
            {
                tokens = new String[] { "" };
                result.addMessage( INVALID_COMMAND, false );
            }
        }
        return tokens;
    }
    
    /**
     * Encapsulates undo/redo logic for the auto command.
     */
    private static class AutoCommand implements Command
    {
        /** Logic to set the auto state. */
        private final BooleanConsumer   setter;
        /** Logic to obtain the auto state. */
        private final BooleanSupplier   getter;
        /** The value to set the auto state on execute. */
        private final boolean           newState;
        /** The auto state before execution. */
        private boolean origState;
        
        /**
         * Constructor.
         * 
         * @param newState  the value to set the auto state on execution
         * @param setter    logic to set the auto state
         * @param getter    logic to obtain the auto state
         */
        public AutoCommand( 
            boolean newState, 
            BooleanConsumer setter, 
            BooleanSupplier getter 
        )
        {
            this.newState = newState;
            this.setter = setter;
            this.getter = getter;
        }
        
        @Override
        public void execute()
        {
            origState = getter.getAsBoolean();
            setter.accept( newState );
        }
        
        @Override
        public void undo()
        {
            setter.accept( origState );
        }
    }
}
