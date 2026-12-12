package com.acmemail.judah.battleship.ui;

import static com.acmemail.judah.battleship.StatusMessages.GRID_NOT_FOUND;
import static com.acmemail.judah.battleship.StatusMessages.INVALID_ARG_COUNT;
import static com.acmemail.judah.battleship.StatusMessages.INVALID_COMMAND;
import static com.acmemail.judah.battleship.StatusMessages.INVALID_COORDINATES;
import static com.acmemail.judah.battleship.StatusMessages.INVALID_GRID;
import static com.acmemail.judah.battleship.StatusMessages.REDO_UNAVAILABLE;
import static com.acmemail.judah.battleship.StatusMessages.UNDO_UNAVAILABLE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.acmemail.judah.battleship.BattleshipException;
import com.acmemail.judah.battleship.Configurator;
import com.acmemail.judah.battleship.Label;
import com.acmemail.judah.battleship.Result;
import com.acmemail.judah.battleship.StatusMessages;
import com.acmemail.judah.battleship.model.Cell2DView;
import com.acmemail.judah.battleship.model.Grid2D;
import com.acmemail.judah.battleship.model.GridCoords;
import com.acmemail.judah.battleship.model.Orientation;
import com.acmemail.judah.battleship.model.Ship2D;
import com.acmemail.judah.battleship.model.ShipType2D;
import com.acmemail.judah.battleship.model.default_ship_types.Battleship;
import com.acmemail.judah.battleship.model.default_ship_types.Carrier;
import com.acmemail.judah.battleship.ui.text.TextTestUtils;
import com.acmemail.judah.battleship.util.Command;

class GamePhaseTextParserTest
{
    private static final String             UNDO            = "undo";
    private static final String             REDO            = "redo";
    private static final String             MISS            = "miss";
    private static final String             HIT             = "hit";
    private static final String             STRIKE          = "strike";
    private static final String             UNSTRIKE        = "unstrike";
    private static final String             UNATTACK        = "unattack";
    private static final String             QUIT            = "quit";
    private static final String             QUITB           = "quit!";
    private static final String             QUIT_ALT        = "q";
    private static final String             QUITB_ALT       = "quit!";
    private static final String             GAME_OVER       = "game-over";
    private static final String             GAME_OVERB      = "game-over!";
    private static final String             GAME_OVER_ALT   = "go";
    private static final String             GAME_OVERB_ALT  = "go!";
    private static final int                NUM_COLS        = 11;
    private static final int                NUM_ROWS        = 13;
    private static final String             OPP_ONE         = "Opponent-1";
    private static final String             OPP_TWO         = "Opponent-2";
    private static final List<ShipType2D>   toDeploy        =
        List.of(
            Battleship.getType(),
            Carrier.getType()
        );
    
    private static final PrintStream            origOut         = System.out;
    private static final ByteArrayOutputStream  byteArrayOut    = 
        new ByteArrayOutputStream();
    private static final PrintStream            testStdOut     = 
        new PrintStream( byteArrayOut, true );
    
    private Grid2D              homeGrid        = Grid2D.getHomeGrid();
    
    public GamePhaseTextParserTest()
    {
        
    }
    
    @BeforeAll
    public static void beforeAll()
    {
        System.setOut( testStdOut );
    }
    
    @AfterAll
    public static void afterAll()
    {
        System.setOut( origOut );
    }
    
    @BeforeEach
    public void beforeEach()
    {
        resetConfig( 2 );
    }
    
    @AfterEach
    public void afterEach()
    {
        testStdOut.flush();
        byteArrayOut.reset();
    }
    
    @ParameterizedTest
    @ValueSource( strings={ 
            QUIT, QUITB, QUIT_ALT, QUITB_ALT,
            GAME_OVER, GAME_OVERB, GAME_OVER_ALT, GAME_OVERB_ALT
        })
    public void testGamePhaseTextParserNullNullNull( String command )
    {
        Result              result  = new Result();
        GamePhaseTextParser parser  = 
            new GamePhaseTextParser( null, null, null );
        parser.execCommand( command, result );
        List<String>        errors  = result.getMessages();
        assertFalse( result.getStatus() );
        assertTrue( errors.size() > 0 );
        String              error   = errors.get( 0 );
        assertTrue( error.contains( StatusMessages.INVALID_COMMAND ) );
    }
    
    @Test
    public void testGamePhaseTextParserNullNullNotnull()
    {
        MessageConsumer     messenger   = (p,m,ti,ty) -> testStdOut.print( m );
        Result              result      = new Result();
        GamePhaseTextParser parser      = 
            new GamePhaseTextParser( null, null, messenger );
        parser.execCommand( "q", result );
        String              message     = byteArrayOut.toString();
        List<String>        errors      = result.getMessages();
        assertFalse( result.getStatus() );
        assertTrue( errors.size() > 0 );
        String              error       = errors.get( 0 );
        assertTrue( error.contains( StatusMessages.INVALID_COMMAND ) );
        assertTrue( message.contains( StatusMessages.INVALID_COMMAND ) );
    }
    
    @Test
    public void testGamePhaseTextParserNotnullNotnullNotnull()
    {
        final String        quitMessage = "quittingMessage";
        final String        goMessage   = "doneMessage";
        BiConsumer<Boolean,Result>  quitProc    = 
            (b,r) -> testStdOut.print( quitMessage );
        BiConsumer<Boolean,Result>  doneProc    = 
            (b,r) -> testStdOut.print( goMessage );
            
        MessageConsumer     messenger   = (p,m,ti,ty) -> testStdOut.print( m );
        Result              result      = new Result();
        GamePhaseTextParser parser      = 
            new GamePhaseTextParser( quitProc, doneProc, messenger );
        
        parser.execCommand( "q", result );
        String              message     = byteArrayOut.toString();
        List<String>        errors      = result.getMessages();
        assertTrue( result.getStatus() );
        assertEquals( 0, errors.size() );
        assertTrue( message.contains( quitMessage ) );
        byteArrayOut.reset();
        
        parser.execCommand( "go", result );
        message = byteArrayOut.toString();
        errors = result.getMessages();
        assertTrue( result.getStatus() );
        assertEquals( 0, errors.size() );
        assertTrue( message.contains( goMessage ) );
        byteArrayOut.reset();
        
        parser.execCommand( "invalid command", result );
        errors  = result.getMessages();
        assertFalse( result.getStatus() );
        assertTrue( errors.size() > 0 );
        String              error   = errors.get( 0 );
        assertTrue( error.contains( StatusMessages.INVALID_COMMAND ) );
    }
    
    @Test
    public void testSimpleMiss()
    {
        Label       label       = new Label( "A1" );
        String      miss        = buildCommand( MISS, OPP_ONE, label );
        Runnable    validator   = () -> assertIsMiss( OPP_ONE, label );

        testSimpleCommand( miss, validator );
    }
    
    @Test
    public void testSimpleHit()
    {
        Label       label       = new Label( "A1" );
        String      hit         = buildCommand( HIT, OPP_ONE, label );
        Runnable    validator   = () -> assertIsHit( OPP_ONE, label );
        testSimpleCommand( hit, validator );
    }
    
    @Test
    public void testSimpleStrike()
    {
        // Strike both an occupied cell and an unoccupied cell
        Label           unoccupied  = getUnoccupiedCell();
        Label           occupied    = getOccupiedCell();
        String          strikeU     = buildCommand( STRIKE, unoccupied );
        String          strikeO     = buildCommand( STRIKE, occupied );
        
        
        testSimpleCommand( strikeU, () -> assertIsStrike( unoccupied ) );
        testSimpleCommand( strikeO, () -> assertIsStrike( occupied ) );
    }
    
    @Test
    public void testSimpleUnattack()
    {
        Label           labelMiss   = new Label( "A1" );
        Label           labelHit    = new Label( "B2" );
        String          miss        = buildCommand( MISS, OPP_ONE, labelMiss );
        String          hit         = buildCommand( HIT, OPP_ONE, labelHit );
        String          unmiss      = buildCommand( UNATTACK, OPP_ONE, labelMiss );
        String          unhit       = buildCommand( UNATTACK, OPP_ONE, labelHit );
        
        testSimpleCommand( miss, () -> assertIsMiss( OPP_ONE, labelMiss ) );
        testSimpleCommand( hit, () -> assertIsHit( OPP_ONE, labelHit ) );

        testSimpleCommand( unmiss, () -> assertNotAttacked( OPP_ONE, labelMiss ) );
        testSimpleCommand( unhit, () -> assertNotAttacked( OPP_ONE, labelHit ) );
    }
    
    @Test
    public void testSimpleUnstrike()
    {
        Label           occupied    = getOccupiedCell();
        Label           unoccupied  = getUnoccupiedCell();
        String          strikeO     = buildCommand( STRIKE, occupied );
        String          strikeU     = buildCommand( STRIKE, unoccupied );
        String          unstrikeO   = buildCommand( UNSTRIKE, occupied );
        String          unstrikeU   = buildCommand( UNSTRIKE, unoccupied );
        
        testSimpleCommand( strikeO, () -> assertIsStrike( occupied ) );
        testSimpleCommand( strikeU, () -> assertIsStrike( unoccupied ) );
        testSimpleCommand( unstrikeO, () -> assertNotStrike( occupied ) );
        testSimpleCommand( unstrikeU, () -> assertNotStrike( unoccupied ) );
    }
    
    @Test
    public void testExecCommand()
    {
        int         startValue  = 5;
        TestCommand tester      = new TestCommand( 5 );
        GamePhaseTextParser parser      = 
            new GamePhaseTextParser( null, null, null );
        int         expValue    = TestCommand.getExpectedValue( startValue );
            
        parser.execCommand( tester );
        assertEquals( expValue, tester.getCurrValue() );
        // can't use testSimple command, because that will instantiate
        // a new parser
        Result      result      = new Result();
        parser.execCommand( UNDO, result );
        assertTrue( result.getStatus() );
        assertEquals( startValue, tester.getCurrValue() );
        parser.execCommand( REDO, result );
        assertTrue( result.getStatus() );
        assertEquals( expValue, tester.getCurrValue() );
    }
    
    @Test
    public void testNoop()
    {
        testSimpleCommand( "", () -> {} );
    }
    
    @ParameterizedTest
    @MethodSource( "invalidCommands" )
    public void testCommandsGoWrong( GoWrong context )
    {
        MessageConsumer     messenger   = (p,m,ti,ty) -> testStdOut.print( m );
        Result              result      = new Result();
        GamePhaseTextParser parser      = 
            new GamePhaseTextParser( null, null, messenger );
        String              command     = context.badCommand();
        parser.execCommand( command, result );

        String              message     = byteArrayOut.toString();
        List<String>        errors      = result.getMessages();
        assertFalse( result.getStatus() );
        assertTrue( errors.size() > 0 );
        String              expError    = context.expError();
        String              error       = errors.get( 0 );
        assertTrue( error.contains( expError ) );
        assertTrue( message.contains( expError ) );
    }
    
    @ParameterizedTest
    @MethodSource( "undoTesters" )
    public void testUndo( UndoContext context )
    {
        GamePhaseTextParser parser      = 
            new GamePhaseTextParser( null, null, null );
        Result              result          = new Result();
        String              command         = context.command();
        BiConsumer<GamePhaseTextParser,Result>setUp           = context.setup();
        Runnable            execValidator   = context.execValidator();
        Runnable            undoValidator   = context.undoValidator();
        
        if ( setUp != null )
            setUp.accept( parser, result );
        
        parser.execCommand( command, result );
        assertTrue( result.getStatus() );
        execValidator.run();
        
        parser.execCommand( UNDO, result );
        assertTrue( result.getStatus() );
        undoValidator.run();
        
        parser.execCommand( REDO, result );
        assertTrue( result.getStatus() );
        execValidator.run();
    }
    
    @Test
    public void testOneOpponent()
    {
        resetConfig( 1 );
        Label       label       = new Label( "A1" );
        // Omit explicit opponent name; there's only one opponent
        // so command should default to it.
        String      miss        = buildCommand( MISS, label );
        Runnable    validator   = () -> assertIsMiss( OPP_ONE, label );

        testSimpleCommand( miss, validator );
    }
    
    @Test
    public void testGridNotFound()
    {
        GamePhaseTextParser parser      = 
            new GamePhaseTextParser( null, null, null );
        Result              result      = new Result();
        Label               label       = new Label( "A1" );
        String              badName     = OPP_ONE + "NotFound";
        String              command     = buildCommand( MISS, badName, label );
        
        parser.execCommand( command, result );
        assertFalse( result.getStatus() );
        List<String>        messages    = result.getMessages();
        assertTrue( 
            TextTestUtils.contains( messages, StatusMessages.GRID_NOT_FOUND )
        );
    }
    
    @ParameterizedTest
    @MethodSource( "invalidArgCountGenerator" )
    public void testInvalidArgCount( String command )
    {
        GamePhaseTextParser parser      = 
            new GamePhaseTextParser( null, null, null );
        Result              result          = new Result();
        parser.execCommand( command, result );
        assertFalse( result.getStatus() );
        List<String>        messages    = result.getMessages();
        assertTrue( 
            TextTestUtils.contains( messages, StatusMessages.INVALID_ARG_COUNT )
        );
    }
    
    private void resetConfig( int numOpponents )
    {
        Grid2D.reset( NUM_ROWS, NUM_COLS );
        Configurator.reset();
        Configurator.nextState();
        assertTrue( Configurator.isConfig() );

        List<Ship2D>    homeShips   = deployVertical( 1, 1 );
        homeGrid = Grid2D.getHomeGrid();
        homeShips.forEach( homeGrid::put );

        new Grid2D( OPP_ONE );

        if ( numOpponents > 1 )
        {
            new Grid2D( OPP_TWO );
        }
        
        Configurator.nextState();
        assertTrue( Configurator.isConfigComplete() );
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
     * Construct a string incorporating
     * the given command and label.
     * Example: {@code strike,A1}.
     * 
     * @param command   the given command
     * @param label     the given label
     * 
     * @return
     *      a string incorporating the given command, name, and label
     */
    private static String buildCommand( 
        String command, 
        Label  label
    )
    {
        String  cmd = command  + "," + label.getLabel();
        return cmd;
    }    

    /**
     * Gets the coordinates of an unoccupied cell
     * on the home grid.
     * 
     * @return  the coordinates of an unoccupied cell on the home grid
     * 
     * @see #getCell(Predicate)
     */
    private static Label getUnoccupiedCell()
    {
        Label       label   = getCell( c -> c.getShip() == null );
        return label;
    }
    
    /**
     * Gets the coordinates of an occupied cell
     * on the home grid.
     * 
     * @return  the coordinates of an occupied cell on the home grid
     * 
     * @see #getCell(Predicate)
     */
    private static Label getOccupiedCell()
    {
        Label       label   = getCell( c -> c.getShip() != null );
        return label;
    }
    
    /**
     * Gets the coordinates of a cell on the home grid
     * that satisfies the given predicate.
     * If such as cell is not found,
     * an assertion is raised.
     * 
     * @return  the coordinates of an occupied cell on the home grid
     */
    private static Label getCell( Predicate<Cell2DView> pred )
    {
        Grid2D      home    = Grid2D.getHomeGrid();
        GridCoords  coords  = null;
        for ( int row = 0 ; coords == null && row < NUM_ROWS ; ++row )
            for ( int col = 0 ; col < NUM_COLS ; ++col )
            {
                coords = new GridCoords( col, row );
                Cell2DView  cell    = home.getCellView( coords );
                if ( pred.test( cell ) )
                    break;
                else
                    coords = null;
            }
        assertNotNull( coords );
        Label       label   = new Label( coords );
        return label;
    }
    
    /**
     * Assert that the current state
     * of the given coordinates on the named grid
     * is attacked/unoccupied.
     * 
     * @param name  the name of the target grid
     * @param label the given coordinates
     */
    private static void assertIsMiss( String name, Label label )
    {
        Grid2D  grid    = Grid2D.getGrid( name );
        // sanity check
        assertNotNull( grid );
        GridCoords      coords      = label.getGridCoords();
        Cell2DView      cell        = grid.getCellView( coords );
        assertTrue( cell.isSplatted() );
        assertFalse( cell.isOpponent() );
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
     * Assert that the current state
     * of the given coordinates on the home grid
     * is attacked.
     * 
     * @param label the given coordinates
     */
    private static void assertIsStrike( Label label )
    {
        Grid2D  grid                = Grid2D.getHomeGrid();
        GridCoords      coords      = label.getGridCoords();
        Cell2DView      cell        = grid.getCellView( coords );
        assertTrue( cell.isSplatted() );
        assertEquals( cell.getShip(), getShip( label ) );
    }
    
    /**
     * Assert that the current state
     * of the given coordinates on the home grid
     * is not-attacked.
     * 
     * @param label the given coordinates
     */
    private static void assertNotStrike( Label label )
    {
        Grid2D          grid        = Grid2D.getHomeGrid();
        GridCoords      coords      = label.getGridCoords();
        Cell2DView      cell        = grid.getCellView( coords );
        assertFalse( cell.isSplatted() );
        assertEquals( cell.getShip(), getShip( label ) );
    }

    
    /**
     * Assert that the current state
     * of the given coordinates on the named grid
     * is not-attacked/not-occupied
     * 
     * @param name  the name of the target grid
     * @param label the given coordinates
     */
    private static void assertNotAttacked( String name, Label label )
    {
        Grid2D  grid    = Grid2D.getGrid( name );
        // sanity check
        assertNotNull( grid );
        GridCoords      coords      = label.getGridCoords();
        Cell2DView      cell        = grid.getCellView( coords );
        assertFalse( cell.isSplatted() );
        assertFalse( cell.isOpponent() );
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
        String command, 
        Runnable validator
    )
    {
        GamePhaseTextParser parser      = 
            new GamePhaseTextParser( null, null, null );
        Result          result      = new Result();
            
        parser.execCommand( command, result );
        assertTrue( result.getStatus() );
        validator.run();
    }
    
    /**
     * Find the ship
     * that occupies the given coordinates.
     * If none, null is returned.
     * 
     * @param label the given coordinates
     * 
     * @return
     *      the ship that occupies the given coordinates;
     *      null is if none
     */
    private static Ship2D getShip( Label label )
    {
        Grid2D          grid        = Grid2D.getHomeGrid();
        GridCoords      coords      = label.getGridCoords();
        Ship2D          ship        =
            grid.getAllShips()
                .stream()
                .filter( s -> s.contains( coords ) )
                .findFirst().orElse( null );
        return ship;
    }
    
    /**
     * Generates a stream of invalid commands
     * for go-wrong testing.
     * 
     * @return  a stream of invalid commands
     */
    private static Stream<GoWrong> invalidCommands()
    {
        String  homeGrid    = Grid2D.getHomeGrid().getName();
        List<GoWrong>   commands    =
            List.of( 
                new GoWrong( STRIKE, INVALID_ARG_COUNT ),
                new GoWrong( STRIKE + ",a1,o", INVALID_ARG_COUNT ),
                new GoWrong( STRIKE + ",xx", INVALID_COORDINATES ),
                new GoWrong( STRIKE + ",a20", INVALID_COORDINATES ),
                
                new GoWrong( UNSTRIKE, INVALID_ARG_COUNT ),
                new GoWrong( UNSTRIKE + ",a1,o", INVALID_ARG_COUNT ),
                new GoWrong( UNSTRIKE + ",xx", INVALID_COORDINATES ),
                new GoWrong( UNSTRIKE + ",a20", INVALID_COORDINATES ),
                
                new GoWrong( MISS + ",a1", GRID_NOT_FOUND ),
                new GoWrong( MISS + "," + OPP_ONE, GRID_NOT_FOUND ),
                new GoWrong( MISS + "," + OPP_ONE + ",A1,x", INVALID_ARG_COUNT ),
                new GoWrong( MISS + "," + OPP_ONE + ",xx", INVALID_COORDINATES ),
                new GoWrong( MISS + "," + OPP_ONE + ",a20", INVALID_COORDINATES ),
                new GoWrong( MISS + "," + homeGrid + ",a1", INVALID_GRID ),
                
                new GoWrong( HIT + ",a1", GRID_NOT_FOUND ),
                new GoWrong( HIT + "," + OPP_ONE, GRID_NOT_FOUND ),
                new GoWrong( HIT + "," + OPP_ONE + ",A1,x", INVALID_ARG_COUNT ),
                new GoWrong( HIT + "," + OPP_ONE + ",xx", INVALID_COORDINATES ),
                new GoWrong( HIT + "," + OPP_ONE + ",20", INVALID_COORDINATES ),
                new GoWrong( HIT + "," + homeGrid + ",a1", INVALID_GRID ),
                
                new GoWrong( UNATTACK + ",a1", GRID_NOT_FOUND ),
                new GoWrong( UNATTACK + "," + OPP_ONE, GRID_NOT_FOUND ),
                new GoWrong( UNATTACK + "," + OPP_ONE + ",A1,x", INVALID_ARG_COUNT ),
                new GoWrong( UNATTACK + "," + OPP_ONE + ",xx", INVALID_COORDINATES ),
                new GoWrong( UNATTACK + "," + OPP_ONE + ",20", INVALID_COORDINATES ),
                new GoWrong( UNATTACK + "," + homeGrid + ",a1", INVALID_GRID ),
                
                new GoWrong( UNDO + ",xx", INVALID_ARG_COUNT ),
                new GoWrong( UNDO, UNDO_UNAVAILABLE ),
                new GoWrong( REDO + ",xx", INVALID_ARG_COUNT ),
                new GoWrong( REDO, REDO_UNAVAILABLE ),
                
                new GoWrong( "notacommand", INVALID_COMMAND ),
                new GoWrong( ",", INVALID_COMMAND ),
                new GoWrong( "    ,    ", INVALID_COMMAND )
            );
            
        return commands.stream();
    }
    
    /**
     * Generates a stream of arguments in the form
     * "setup logic", "command to execute",
     * "execute (and redo) validator", "undo validator";
     * 
     * @return  a stream of arguments for testing undo/redo
     */
    private static Stream<UndoContext> undoTesters()
    {
        List<UndoContext>   list        = new ArrayList<>();
        Label               occupied    = getOccupiedCell();

        Label[]     labelArr    = new Label[1];
        String[]    commandArr  = new String[1];
        
        labelArr[0] = new Label( "A1" );
        commandArr[0] = buildCommand( MISS, OPP_ONE, labelArr[0] );
        list.add( 
            new UndoContext(
                null,
                commandArr[0],
                () -> assertIsMiss( OPP_ONE, labelArr[0] ),
                () -> assertNotAttacked( OPP_ONE, labelArr[0] )
            )
        );

        labelArr[0] = new Label( "A1" );
        commandArr[0] = buildCommand( HIT, OPP_ONE, labelArr[0] );
        list.add( 
            new UndoContext(
                null,
                commandArr[0],
                () -> assertIsHit( OPP_ONE, labelArr[0] ),
                () -> assertNotAttacked( OPP_ONE, labelArr[0] )
            )
        );

        labelArr[0] = new Label( "A1" );
        commandArr[0] = buildCommand( STRIKE, labelArr[0] );
        list.add( 
            new UndoContext(
                null,
                commandArr[0],
                () -> assertIsStrike( labelArr[0] ),
                () -> assertNotStrike( labelArr[0] )
            )
        );
        
        labelArr[0] = new Label( "A1" );
        BiConsumer<GamePhaseTextParser,Result>   setup   = (p,r) -> {
            String  command = buildCommand( STRIKE, labelArr[0] );
            p.execCommand( command, r );
            assertTrue( r.getStatus() );
            assertIsStrike( labelArr[0] );
        };
        commandArr[0] = buildCommand( UNSTRIKE, labelArr[0] );
        list.add( 
            new UndoContext(
                setup,
                commandArr[0],
                () -> assertNotStrike( labelArr[0] ),
                () -> assertIsStrike( labelArr[0] )
            )
        );

        labelArr[0] = new Label( "A1" );
        commandArr[0] = buildCommand( UNSTRIKE, labelArr[0] );
        list.add( 
            new UndoContext(
                null,
                commandArr[0],
                () -> assertNotStrike( labelArr[0] ),
                () -> assertNotStrike( labelArr[0] )
            )
        );
        
        labelArr[0] = new Label( "A1" );
        setup   = (p,r) -> {
            String  command = buildCommand( HIT, OPP_ONE, labelArr[0] );
            p.execCommand( command, r );
            assertTrue( r.getStatus() );
            assertIsHit( OPP_ONE, labelArr[0] );
        };
        commandArr[0] = buildCommand( UNATTACK, OPP_ONE, labelArr[0] );
        list.add( 
            new UndoContext(
                setup,
                commandArr[0],
                () -> assertNotAttacked( OPP_ONE, labelArr[0] ),
                () -> assertIsHit( OPP_ONE, labelArr[0] )
            )
        );
        
        labelArr[0] = new Label( "A1" );
        setup   = (p,r) -> {
            String  command = buildCommand( MISS, OPP_ONE, labelArr[0] );
            p.execCommand( command, r );
            assertTrue( r.getStatus() );
            assertIsMiss( OPP_ONE, labelArr[0] );
        };
        commandArr[0] = buildCommand( UNATTACK, OPP_ONE, labelArr[0] );
        list.add( 
            new UndoContext(
                setup,
                commandArr[0],
                () -> assertNotAttacked( OPP_ONE, labelArr[0] ),
                () -> assertIsMiss( OPP_ONE, labelArr[0] )
            )
        );
        
        commandArr[0] = buildCommand( UNATTACK, OPP_ONE, labelArr[0] );
        list.add( 
            new UndoContext(
                null,
                commandArr[0],
                () -> assertNotAttacked( OPP_ONE, labelArr[0] ),
                () -> assertNotAttacked( OPP_ONE, labelArr[0] )
            )
        );

        labelArr[0] = new Label( "A1" );
        setup = (p,r) -> {
            String  command = buildCommand( HIT, OPP_ONE, labelArr[0] );
            p.execCommand( command, r );
            assertTrue( r.getStatus() );
            assertIsHit( OPP_ONE, labelArr[0] );
        };
        commandArr[0] = buildCommand( MISS, OPP_ONE, labelArr[0] );
        list.add( 
            new UndoContext(
                setup,
                commandArr[0],
                () -> assertIsMiss( OPP_ONE, labelArr[0] ),
                () -> assertIsHit( OPP_ONE, labelArr[0] )
            )
        );

        labelArr[0] = new Label( "A1" );
        commandArr[0] = buildCommand( STRIKE, occupied );
        setup = (p,r) -> {
            p.execCommand( commandArr[0], r );
            assertTrue( r.getStatus() );
            assertIsStrike( occupied );
        };
        list.add( 
            new UndoContext(
                setup,
                commandArr[0],
                () -> assertIsStrike( occupied ),
                () -> assertIsStrike( occupied )
            )
        );

        return list.stream();
    }
    
    /**
     * Generate a stream of arguments for testing "INVALID ARGUMENT COUNT."
     * 
     * @return  a stream of arguments for testing "INVALID ARGUMENT COUNT"
     */
    private static Stream<String> invalidArgCountGenerator()
    {
        final String    excessArg   = ",arg";
        final String    opponent    = "," + OPP_ONE;
        final String    label       = ",A1";
        List<String>    list    =
            List.of(
                UNDO + excessArg,
                REDO + excessArg,
                MISS,
                MISS + opponent + label + excessArg,
                HIT,
                HIT + opponent + label + excessArg,
                UNATTACK,
                UNATTACK + opponent + label + excessArg,
                STRIKE,
                STRIKE + label + excessArg,
                UNSTRIKE,
                UNSTRIKE + label + excessArg
            );
        
        return list.stream();
    }
    
    private static class TestCommand implements Command
    {
        private int priorValue  = -1;
        private int currValue;
        
        public TestCommand( int startValue )
        {
            currValue = startValue;
        }
        
        @Override
        public void execute()
        {
            priorValue = currValue;
            currValue = getExpectedValue( currValue );
        }

        @Override
        public void undo()
        {
            currValue = priorValue;      
        }
        
        public int getCurrValue()
        {
            return currValue;
        }
        
        public static int getExpectedValue( int from )
        {
            int too = 2 * from + 1;
            return too;
        }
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
    
    private record UndoContext(
        BiConsumer<GamePhaseTextParser,Result> setup,
        String  command,
        Runnable execValidator,
        Runnable undoValidator
    )
    {
    }
}
