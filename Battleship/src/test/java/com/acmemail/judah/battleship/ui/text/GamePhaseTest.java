package com.acmemail.judah.battleship.ui.text;

import static com.acmemail.judah.battleship.StatusMessages.FAILURE;
import static com.acmemail.judah.battleship.StatusMessages.HELP_END;
import static com.acmemail.judah.battleship.StatusMessages.INVALID_ARG;
import static com.acmemail.judah.battleship.StatusMessages.INVALID_ARG_COUNT;
import static com.acmemail.judah.battleship.StatusMessages.INVALID_COMMAND;
import static com.acmemail.judah.battleship.StatusMessages.SUCCESS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.acmemail.judah.battleship.BasicProvisioner;
import com.acmemail.judah.battleship.BattleshipException;
import com.acmemail.judah.battleship.Configurator;
import com.acmemail.judah.battleship.Label;
import com.acmemail.judah.battleship.Provisioner;
import com.acmemail.judah.battleship.artwork.text.TextGridConstants;
import com.acmemail.judah.battleship.model.Cell2DView;
import com.acmemail.judah.battleship.model.Grid2D;
import com.acmemail.judah.battleship.model.GridCoords;
import com.acmemail.judah.battleship.model.Orientation;
import com.acmemail.judah.battleship.model.Ship2D;
import com.acmemail.judah.battleship.model.ShipType2D;
import com.acmemail.judah.battleship.model.default_ship_types.Battleship;
import com.acmemail.judah.battleship.model.default_ship_types.Carrier;

/**
 * Tests the logic that belongs to {@code GamePhase} itself:
 * construction, the help/show/auto commands,
 * the quit/game-over confirmation loop,
 * and the wiring between {@code GamePhase} and
 * {@link GamePhaseTextParser}.
 * Command parsing, validation, and undo/redo logic
 * for the grid-mutating commands (strike, unstrike, hit, miss, unattack)
 * is delegated to {@link GamePhaseTextParser}
 * and is tested exhaustively there;
 * it is not re-tested here,
 * except for a single round-trip smoke test
 * ({@link #testSimpleHit()}) confirming the delegation works end-to-end.
 */
class GamePhaseTest
{
    private static final String             AUTO            = "auto";
    private static final String             UNDO            = "undo";
    private static final String             REDO            = "redo";
    private static final String             MISS            = "miss";
    private static final String             HIT             = "hit";
    private static final String             SHOW            = "show";
    private static final String             QUITB           = "quit!";
    private static final int                NUM_COLS        = 11;
    private static final int                NUM_ROWS        = 13;
    private static final String             OPP_ONE         = "Opponent-1";
    private static final String             OPP_TWO         = "Opponent-2";
    private static final List<ShipType2D>   toDeploy        =
        List.of(
            Battleship.getType(),
            Carrier.getType()
        );

    private Grid2D              homeGrid        = Grid2D.getHomeGrid();

    @BeforeEach
    public void beforeEach()
    {
        resetConfig();
    }

    @Test
    public void testGamePhase()
    {
        new GamePhase();
    }

    @Test
    public void testGamePhaseReaderPrintStream()
    {
        StringReader    strReader   = new StringReader( "abcd" );
        new GamePhase( strReader, System.out );

        // Exercise unusual path where caller passes a BufferedReader explicitly
        BufferedReader  bufReader   = new BufferedReader( strReader );
        new GamePhase( bufReader, System.out );
    }

    @Test
    public void testSimpleHit()
    {
        Label           label       = new Label( "A1" );
        String          hit         = buildCommand( HIT, OPP_ONE, label );
        Consumer<RoundTripResult>   validator   =
            r -> assertIsHit( OPP_ONE, label );
        testSimpleCommand( List.of( hit ), validator );
    }

    @Test
    public void testAutoNoArg()
    {
        List<String>                script      = List.of( AUTO, QUITB );
        Consumer<RoundTripResult>   validator   = r -> {
            List<String>        rawFeedback = r.feedback();
            RoundTripParser     parser      = new RoundTripParser( rawFeedback );
            List<CommandBucket> buckets     = parser.buckets;
            //sanity check
            assertTrue( buckets.size() > 0 );
            CommandBucket       bucket0     = buckets.get( 0 );
            assertTrue( hasAutoUpdate( bucket0 ) );
        };
        testSimpleCommand( script, validator );
    }

    @Test
    public void testAuto()
    {
        testAutoOff( auto( "off" ) );
    }

    @Test
    public void testAutoUndo()
    {
        testAutoOff( UNDO );
    }

    @Test
    public void testAutoRedo()
    {
        Label           label       = new Label( "a1" );
        String          autoOn      = auto( "on" );
        String          autoOff     = auto( "off" );
        String          miss        = buildCommand( MISS, OPP_ONE, label );
        List<String>    script      =
            List.of(
                autoOff, // bucket[0]; expect no-update to follow
                autoOn,  // bucket[1]; expect update to follow
                UNDO,    // bucket[2]; expect no-update to follow
                REDO,    // bucket[3]; expect update to follow
                miss,    // bucket[4]; expect update to follow
                autoOff, // bucket[5]; expect no-update to follow
                UNDO,    // bucket[6]; expect update to follow
                miss,    // bucket[7]; expect update to follow
                QUITB    // bucket[8]; update not tested
            );
        List<Boolean>    expResults  =
            List.of(
                false,   // bucket[0]; expect no-update to follow
                true,    // bucket[1]; expect update to follow
                false,   // bucket[2]; expect no-update to follow
                true,    // bucket[3]; expect update to follow
                true,    // bucket[4]; expect update to follow
                false,   // bucket[5]; expect no-update to follow
                true,    // bucket[6]; expect update to follow
                true,    // bucket[7]; expect update to follow
                false    // bucket[8]; update not tested
            );
        // sanity check
        assertEquals( script.size(), expResults.size() );
        RoundTripResult     result      = execRoundTrip( script );
        List<String>        rawFeedback = result.feedback();
        RoundTripParser     parser      = new RoundTripParser( rawFeedback );
        List<CommandBucket> buckets     = parser.buckets;

        int                 bucketCount = buckets.size();
        // sanity check
        assertEquals( script.size(), bucketCount );

        assertFalse( TextTestUtils.contains( rawFeedback, FAILURE ) );
        assertTrue( TextTestUtils.contains( rawFeedback, SUCCESS ) );
        assertTrue( result.phase().isQuit() );

        int numLoops    = bucketCount - 1;
        for ( int inx = 0 ; inx < numLoops ; ++inx )
        {
            String          strInx      = String.valueOf( inx );
            CommandBucket   bucket      = buckets.get( inx );
            boolean         expResult   = expResults.get( inx );
            boolean         actResult   = hasAutoUpdate( bucket );
            assertEquals( expResult, actResult, strInx );
        }
    }

    @Test
    public void testShow()
    {
        String          autoOff     = auto( "off" );
        List<String>    script      =
            List.of(
                autoOff, // bucket[0]; expect no-update to follow
                SHOW,    // bucket[1]; expect no auto-update to follow;
                         //            expect command output to contain update
                QUITB    // bucket[2]
            );
        RoundTripResult     result      = execRoundTrip( script );
        List<String>        rawFeedback = result.feedback();
        RoundTripParser     parser      = new RoundTripParser( rawFeedback );
        List<CommandBucket> buckets     = parser.buckets;
        assertFalse( TextTestUtils.contains( rawFeedback, FAILURE ) );
        assertTrue( TextTestUtils.contains( rawFeedback, SUCCESS ) );
        assertTrue( result.phase().isQuit() );
        assertEquals( script.size(), buckets.size() );

        CommandBucket       bucket0     = buckets.get( 0 );
        CommandBucket       bucket1     = buckets.get( 1 );
        assertFalse( hasAutoUpdate( bucket0 ) );
        assertFalse( hasUpdateOutput( bucket0 ) );
        assertFalse( hasAutoUpdate( bucket1 ) );
        assertTrue( hasUpdateOutput( bucket1 ) );
    }

    @ParameterizedTest
    @ValueSource( strings= { "", "   " } )
    public void testNoop( String noop )
    {
        testSimpleCommand( List.of( noop ), r -> {} );
    }

    @ParameterizedTest
    @ValueSource( strings= { "?", "h", "help" } )
    public void testHelp( String help )
    {
        List<String>    script  = List.of( help, QUITB );
        RoundTripResult     result      = execRoundTrip( script );
        List<String>        rawFeedback = result.feedback();
        assertFalse( TextTestUtils.contains( rawFeedback, FAILURE ) );
        assertTrue( TextTestUtils.contains( rawFeedback, SUCCESS ) );
        assertTrue( TextTestUtils.contains( rawFeedback, HELP_END ) );
    }

    @ParameterizedTest
    @ValueSource( strings= { "q", "quit" } )
    public void testQuit( String quit )
    {
        List<String>    script  = List.of( quit, "NO", quit, "YES" );
        testGameExit( script, true );
    }
    @ParameterizedTest
    @ValueSource( strings= { "q!", "quit!" } )
    public void testQuitReally( String quit )
    {
        List<String>    script  = List.of( quit );
        testGameExit( script, true );
    }

    @ParameterizedTest
    @ValueSource( strings= { "go", "game-over" } )
    public void testGameOver( String gameOver )
    {
        List<String>    script  = List.of( gameOver, "NO", gameOver, "YES" );
        testGameExit( script, false );
    }

    @ParameterizedTest
    @ValueSource( strings= { "go!", "game-over!" } )
    public void testGameOverReally( String gameOver )
    {
        List<String>    script  = List.of( gameOver );
        testGameExit( script, false );
    }

    @ParameterizedTest
    @MethodSource( "invalidCommands" )
    public void testCommandsGoWrong( GoWrong context )
    {
        String          command     = context.badCommand();
        List<String>    script      = List.of( command, QUITB );
        RoundTripResult result      = execRoundTrip( script );
        List<String>    rawFeedback = result.feedback();
        assertTrue( TextTestUtils.contains( rawFeedback, FAILURE ) );
        String          expError    = context.expError();
        assertTrue( TextTestUtils.contains( rawFeedback, expError ), command );
    }

    /**
     * Execute a script, and validate the result.
     * The quit-really command is automatically
     * added to the end of the list of commands
     * supplied by the caller.
     *
     * @param commands  the commands constituting the script
     * @param setupValidator logic to validate the result
     */
    private void testSimpleCommand(
        List<String> commands,
        Consumer<RoundTripResult> validator
    )
    {
        List<String>    script      = new ArrayList<>( commands );
        script.add( QUITB );
        RoundTripResult result      = execRoundTrip( script );
        List<String>    feedback    = result.feedback();
        assertTrue( TextTestUtils.contains( feedback, SUCCESS ) );
        assertFalse( TextTestUtils.contains( feedback, FAILURE ) );
        assertTrue( result.phase().isQuit() );
        validator.accept( result );
    }

    /**
     * Test toggling the auto command.
     * First: explicitly make sure auto is off.
     * Second: Turn auto on using "auto,on"
     * and verify that auto is on.
     * Third: turn auto off, using the user supplied command;
     * this should be either "auto,off" or "undo".
     * Verify that auto is off.
     *
     * @param turnOff   the command to turn auto off
     */
    private void testAutoOff( String turnOff )
    {
        Label           label       = new Label( "a1" );
        String          autoOn      = auto( "on" );
        String          autoOff     = auto( "off" );
        String          miss        = buildCommand( MISS, OPP_ONE, label );
        List<String>    script      =
            List.of(
                autoOff, // bucket[0]; expect no-update to follow
                autoOn,  // bucket[1]; expect update to follow
                turnOff, // bucket[2]; expect no-update to follow
                miss,    // bucket[3]; expect no-update to follow
                QUITB    // bucket[4]; update not tested
            );
        RoundTripResult     result      = execRoundTrip( script );
        List<String>        rawFeedback = result.feedback();
        RoundTripParser     parser      = new RoundTripParser( rawFeedback );
        List<CommandBucket> buckets     = parser.buckets;
        assertFalse( TextTestUtils.contains( rawFeedback, FAILURE ) );
        assertTrue( TextTestUtils.contains( rawFeedback, SUCCESS ) );
        assertTrue( result.phase().isQuit() );
        assertEquals( script.size(), buckets.size() );

        assertFalse( hasAutoUpdate( buckets.get( 0 ) ) );
        assertTrue( hasAutoUpdate( buckets.get( 1 ) ) );
        assertFalse( hasAutoUpdate( buckets.get( 2 ) ) );
        assertFalse( hasAutoUpdate( buckets.get( 3 ) ) );
        assertFalse( hasAutoUpdate( buckets.get( 4 ) ) );
    }

    /**
     * Execute a given script
     * ending with a quit or game-over.
     * Every command in the script
     * must complete successfully.
     * Validate the result.
     *
     * @param script    script to execute
     * @param expQuit   expected return from GamePhase.isQuit().
     */
    private void testGameExit(
        List<String> script,
        boolean expQuit
    )
    {
        RoundTripResult     result      = execRoundTrip( script );
        List<String>        rawFeedback = result.feedback();
        assertFalse( TextTestUtils.contains( rawFeedback, FAILURE ) );
        assertTrue( TextTestUtils.contains( rawFeedback, SUCCESS ) );
        assertEquals( expQuit, result.phase().isQuit() );
    }

    /**
     * Construct a string incorporating
     * the given command, name, and label.
     * Example: {@code miss,Paul,A1}.
     *
     * @param command   the given command
     * @param name      the given name
     * @param label     the given label
     *
     * @return
     *      a string incorporating the given command, name, and label
     */
    private static String buildCommand(
        String command,
        String name,
        Label  label
    )
    {
        String  cmd = command + "," + name + "," + label.getLabel();
        return cmd;
    }

    /**
     * Generate an auto-update command using the given label.
     *
     * @param arg   the given argument
     *
     * @return an auto-update command incorporating arg
     */
    private static String auto( String arg )
    {
        String  auto    = AUTO + "," + arg;
        return auto;
    }

    /**
     * Assert that the current state
     * of the given coordinates on the named grid
     * is attacked/occupied.
     *
     * @param name  the name of the target grid
     * @param label the given coordinates
     */
    private static void assertIsHit( String name, Label label )
    {
        Grid2D  grid    = Grid2D.getGrid( name );
        // sanity check
        assertNotNull( grid );
        GridCoords      coords      = label.getGridCoords();
        Cell2DView      cell        = grid.getCellView( coords );
        assertTrue( cell.isSplatted() );
        assertTrue( cell.isOpponent() );
    }

    /**
     * Return true if the given bucket's suffix
     * appears to contain an update block.
     * Not to be confused with a bucket
     * that contains an update block
     * in it's output,
     * as will be the case of the SHOW command.
     *
     * @param bucket    the given bucket
     *
     * @return  true if bucket appears to contain an update block
     *
     * @see #hasUpdate(List)
     * @see CommandBucket
     */
    private static boolean hasAutoUpdate( CommandBucket bucket )
    {
        List<String>    suffix      = bucket.suffix();
        boolean         result      = hasUpdate( suffix );
        return result;
    }

    /**
     * Return true if the given bucket's output
     * appears to contain an update block.
     * Not to be confused with a bucket
     * that contains an update block
     * in it's suffix,
     * as will be the case when auto-update is turned on.
     *
     * @param bucket    the given bucket
     *
     * @return  true if bucket appears to contain an update block
     *
     * @see #hasUpdate(List)
     * @see CommandBucket
     */
    private static boolean hasUpdateOutput( CommandBucket bucket )
    {
        List<String>    output      = bucket.output();
        boolean         result      = hasUpdate( output );
        return result;
    }


    /**
     * Return true if the given lines of text
     * appear to contain an update block.
     * This is the block of text
     * that encapsulates the text-based display
     * of the game's physical grid.
     * An exhaustive analysis is not performed;
     * we're just looking for a few strings
     * that are expected to be contained
     * in the update block
     * and not elsewhere.
     *
     * @param text  the given lines of text
     *
     * @return  true if bucket appears to contain an update block
     */
    private static boolean hasUpdate( List<String> text )
    {
        String          vLineStr    = String.valueOf( TextGridConstants.VLINE );
        boolean         result      =
            TextTestUtils.contains( text, OPP_ONE ) &&
            TextTestUtils.contains( text, OPP_TWO ) &&
            TextTestUtils.contains( text, vLineStr );
        return result;
    }

    /**
     * Encapsulates a simple algorithm
     * for vertically deploying ships on a grid.
     * The ship-types to deploy are specified in
     * {@link #toDeploy}.
     * In order to prevent multiple grids
     * from appearing identical,
     * the caller chooses the deployment orientation
     * (see also {@link #deployHorizontal(int, int)},
     * and the deployment row and starting column.
     * The deployment row should be chosen
     * so that the longest ship
     * will not exceed the grid bounds.
     * If the algorithm fails
     * (if a ship falls outside the grid,
     * or two ships are allocated the same cell(s))
     * an assertion is thrown.
     *
     * @param row       the deployment row
     * @param startCol  the starting column
     *
     * @return  a list of deployed ships
     *
     * @throws BattleshipException if the algorithm fails
     */
    private List<Ship2D> deployVertical( int row, int startCol )
    {
        Orientation orient  = Orientation.VERTICAL;
        List<Ship2D>    ships   = new ArrayList<>();
        IntStream.range( 0, toDeploy.size() ).forEach( i -> {
                ShipType2D  type    = toDeploy.get( i );
                int         xco     = startCol + 2 * i + 1;
                GridCoords  coords  = new GridCoords( xco, row );
                Ship2D      ship    = new Ship2D( type, coords, orient );
                ships.add( ship );
            });
        return ships;
    }

    /**
     * Encapsulates a simple algorithm
     * for horizontally deploying ships on a grid.
     * The ship-types to deploy are specified in
     * {@link #toDeploy}.
     * In order to prevent multiple grids
     * from appearing identical,
     * the caller chooses the deployment orientation
     * (see also {@link #deployVertical(int, int)},
     * and the deployment column and starting row.
     * The deployment column should be chosen
     * so that the longest ship
     * will not exceed the grid bounds.
     * If the algorithm fails
     * (if a ship falls outside the grid,
     * or two ships are allocated the same cell(s))
     * an assertion is thrown.
     *
     * @param col       the deployment column
     * @param startRow  the starting row
     *
     * @return  a list of deployed ships
     *
     * @throws BattleshipException if the algorithm fails
     */
    @SuppressWarnings("unused")
    private List<Ship2D> deployHorizontal( int col, int startRow )
    {
        Orientation     orient  = Orientation.HORIZONTAL;
        List<Ship2D>    ships   = new ArrayList<>();
        IntStream.range( 0, toDeploy.size() ).forEach( i -> {
                ShipType2D  type    = toDeploy.get( i );
                int         yco     = startRow + 2 * i + 1;
                GridCoords  coords  = new GridCoords( col, yco );
                Ship2D      ship    = new Ship2D( type, coords, orient );
                ships.add( ship );
            });
        return ships;
    }

    /**
     * Generates a stream of invalid commands
     * for go-wrong testing.
     * Only commands validated by {@code GamePhase} itself
     * (the auto command, the default-dispatch to
     * {@link GamePhaseTextParser}, and malformed/comma-only input)
     * are represented here;
     * validation of the grid-mutating commands themselves
     * is tested exhaustively in {@code GamePhaseTextParserTest}.
     *
     * @return  a stream of invalid commands
     */
    private static Stream<GoWrong> invalidCommands()
    {
        List<GoWrong>   commands    =
            List.of(
                new GoWrong( AUTO + ",invalid", INVALID_ARG ),
                new GoWrong( AUTO + ",on,xx", INVALID_ARG_COUNT ),

                new GoWrong( "notacommand", INVALID_COMMAND ),
                new GoWrong( ",", INVALID_COMMAND ),
                new GoWrong( "    ,    ", INVALID_COMMAND )
            );

        return commands.stream();
    }

    /**
     * Execute a given script on a GamePhase object
     * and return the result.
     *
     * @param script the given script
     *
     * @return
     *      a {@link RoundTripResult} object
     *      containing the result of executing
     *      the given script
     */
    private static RoundTripResult execRoundTrip(
        List<String> script
    )
    {
        assertTrue( Configurator.isConfigComplete() );
        Provisioner     prov        = new BasicProvisioner();
        PhaseGetter     getter      =
            (r,p) -> new GamePhase( r, p );

        RoundTripResult result      =
            TextTestUtils.execRoundTrip( prov, getter, script );
        return result;
    }

    /**
     * Reset the grid configuration to an initial state.
     * The initial state consists of:
     * <ul>
     * <li>The home grid, configured with several deployed ships.</li>
     * <li>Grids for two opponents.</li>
     * <li>No game-phase commands executed.</li>
     * </ul>
     */
    private void resetConfig()
    {
        Grid2D.reset( NUM_ROWS, NUM_COLS );
        Configurator.reset();
        Configurator.nextState();
        assertTrue( Configurator.isConfig() );

        List<Ship2D>    homeShips   = deployVertical( 1, 1 );
        homeGrid = Grid2D.getHomeGrid();
        homeShips.forEach( homeGrid::put );

        new Grid2D( OPP_ONE );
        new Grid2D( OPP_TWO );

        Configurator.nextState();
        assertTrue( Configurator.isConfigComplete() );
    }

    /**
     * Encapsulate an invalid command,
     * and the expected error message
     * to be obtained from attempting to execute the command.
     *
     * @param   command     the invalid command
     * @param   expError    the expected error message
     */
    private record GoWrong( String badCommand, String expError )
    {
    }
}
