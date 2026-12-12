package com.acmemail.judah.battleship.ui;

import static com.acmemail.judah.battleship.StatusMessages.GRID_NOT_FOUND;
import static com.acmemail.judah.battleship.StatusMessages.INVALID_ARG_COUNT;
import static com.acmemail.judah.battleship.StatusMessages.INVALID_COMMAND;
import static com.acmemail.judah.battleship.StatusMessages.INVALID_COORDINATES;
import static com.acmemail.judah.battleship.StatusMessages.INVALID_GRID;
import static com.acmemail.judah.battleship.StatusMessages.REDO_UNAVAILABLE;
import static com.acmemail.judah.battleship.StatusMessages.UNDO_UNAVAILABLE;

import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;

import com.acmemail.judah.battleship.Label;
import com.acmemail.judah.battleship.Result;
import com.acmemail.judah.battleship.model.Cell2DView;
import com.acmemail.judah.battleship.model.Grid2D;
import com.acmemail.judah.battleship.model.GridCoords;
import com.acmemail.judah.battleship.util.Command;
import com.acmemail.judah.battleship.util.UndoRedoManager;

/**
 * This is a text parser for the GAME phase of the game.
 * It is designed to be used by any client
 * that accepts text input from any source,
 * which could be the keyboard, a JOptionPane input dialog,
 * or a full blown GUI; as such, it is ignorant
 * of input and output mechanisms.
 * However, the client can configure a MessageConsumer
 * during instantiation, in which case
 * error messages will be reduced to a multi-line string
 * and forwarded to the consumer.
 * <p>
 * <strong>Limitations: </strong>
 * the commands that can be processed
 * are limited to undo, redo,
 * and commands that apply to the state of the home and opponent grids;
 * unrecognized commands will result in an error state.
 * At the time of instantiation,
 * the client may provide consumers that will be invoked
 * if the QUIT or GAME-OVER commands are encountered;
 * if not configured,
 * the QUIT and GAME-OVER commands
 * will be treated as unrecognized commands.
 * See {@link #execCommand(String, Result)}.
 * <p>
 * <strong>General procedure: </strong>
 * the client should pre-process the text command,
 * intercepting commands that apply strictly to the client,
 * for example, commands to redisplay the grid(s).
 * If not pre-processed,
 * the command can be passed to this facility;
 * a Result object will be returned
 * containing the status of the operation
 * (success or failure)
 * and any error messages.
 * <p>
 * <strong>Undo/redo support: </strong>
 * There is a separate entry point
 * that allows clients to insert client-specific commands
 * into the undo/redo stack.
 * The client performs all validation processing and,
 * if valid,
 * formats a {@link Command} object
 * and passes it to {@link #execCommand(Command)}.
 * The command object is blindly added to the undo/redo stack
 * via {@link UndoRedoManager#executeCommand(Command)}.
 */
public class GamePhaseTextParser
{
    /** 
     * Consumer optionally provided by the client
     * to be invoked when the QUIT command is encountered.
     */
    private final BiConsumer<Boolean,Result>    quitProc;
    /** 
     * Consumer optionally provided by the client
     * to be invoked when the GAME-OVER command is encountered.
     */
    private final BiConsumer<Boolean,Result>    gameOverProc;
    /** 
     * Consumer optionally provided by the client
     * to which error messages are forwarded.
     */
    private final MessageConsumer               messageProc;
    /** Undo/redo stacks. */
    private final UndoRedoManager   undoStack   = new UndoRedoManager();

    
    /**
     * Constructor.
     * 
     * @param quitProc      
     *      optional consumer for processing QUIT commands; may be null
     * @param gameOverProc
     *      optional consumer for processing GAME-OVER commands; may be null
     * @param messageProc
     *      optional consumer for processing error messages; may be null
     */
    public GamePhaseTextParser( 
        BiConsumer<Boolean,Result>  quitProc,
        BiConsumer<Boolean,Result>  gameOverProc,
        MessageConsumer             messageProc
    )
    {
        this.quitProc = quitProc;
        this.gameOverProc = gameOverProc;
        this.messageProc = messageProc;
    }
    
    /**
     * Execute a command;
     * identification of the command is case-insensitive.
     * After execution,
     * errors will be reported to the {@link #messageProc}
     * if provided.
     * The Result container provided by the client
     * is modified to reflect the status of the operation.
     * 
     * @param command   the command to execute; may not be null
     * @param result    
     *      container for returning execution status; may not be null
     */
    public void execCommand( String command, Result result )
    {
        Objects.requireNonNull( command, "command" );
        Objects.requireNonNull( result, "result" );
        result.setStatus( true );
        String[]    args        = split( command, result );
        // Note: split will never return a 0-length array
        String      workCommand = args[0].trim().toUpperCase();
        switch ( workCommand )
        {
        case "S", "STRIKE" -> strike( command, result );
        case "UNSTRIKE" -> unstrike( command, result );
        case "HIT" -> attack( command, true, result );
        case "MISS" -> attack( command, false, result );
        case "U", "UNDO" -> undo( command, result );
        case "R", "REDO" -> redo( command, result );
        case "UNATTACK" -> unattack( command, result );
        case "" -> noop();
        case "Q", "QUIT" -> accept( quitProc, false, result );
        case "Q!", "QUIT!" -> accept( quitProc, true, result );
        case "GO", "GAME-OVER" -> accept( gameOverProc, false, result );
        case "GO!", "GAME-OVER!" -> accept( gameOverProc, true, result );
        default -> result.addMessage( INVALID_COMMAND, false );
        }
        if ( messageProc != null && !result.getStatus() )
        {
            String message = String.join( "\n", result.getMessages() );
            messageProc.postMessage( null, message, null, 0 );
        }
    }
    
    /**
     * Execute a given command.
     * No validation processing is performed.
     * The purpose of this method
     * is to allow the client
     * to execute a command
     * in the context of the undo/redo manager.
     * 
     * @param command   the given command
     */
    public void execCommand( Command command )
    {
        undoStack.executeCommand( command );
    }
    
    /**
     * Convenience method for processing QUIT and GAME-OVER commands.
     * If non-null,
     * the corresponding consumer supplied by the client
     * is invoked,
     * otherwise an INVALID_COMMAND is asserted.
     * 
     * @param consumer  the consumer to invoke
     * @param arg       boolean argument to be passed to the consumer
     * @param result    Result argument to be passed to the consumer
     */
    private static void accept( 
        BiConsumer<Boolean,Result> consumer,
        boolean arg,
        Result result
    )
    {
        if ( consumer == null )
            result.addMessage( INVALID_COMMAND, false );
        else
            consumer.accept( arg, result );
    }
    
    /**
     * Validates and executes an undo command.
     * The operation can fail because the command is formatted incorrectly,
     * or because there is nothing to undo.
     * The caller passes a Result object
     * in which the status of the operation is reported.
     * 
     * @param command   the command to execute
     * @param result    container for the result of the operation
     */
    private void undo( String command, Result result )
    {
        String[]    args        = split( command, result );
        if ( !result.getStatus() )
            ; // error message is already in Result
        else if ( args.length > 1 )
            result.addMessage( INVALID_ARG_COUNT, false );
        else if ( !undoStack.hasUndo() )
            result.addMessage( UNDO_UNAVAILABLE, false );
        else
            undoStack.undo();
    }
    
    /**
     * Validates and executes a redo command.
     * The operation can fail because the command is formatted incorrectly,
     * or because there is nothing to redo.
     * The caller passes a Result object
     * in which the status of the operation is reported.
     * 
     * @param command   the command to execute
     * @param result    container for the result of the operation
     */
    private void redo( String command, Result result )
    {
        String[]    args        = split( command, result );
        if ( !result.getStatus() )
            ; // error message set by split
        else if ( args.length > 1 )
            result.addMessage( INVALID_ARG_COUNT, false );
        else if ( !undoStack.hasRedo() )
            result.addMessage( REDO_UNAVAILABLE, false );
        else
            undoStack.redo();
    }
    
    /**
     * Execute an unattack command on an opponent's grid,
     * presumably reversing a prior hit or miss command.
     * Explicitly resets the is-attacked and is-occupied 
     * state of the target cell.
     * The command can fail because it's improperly formatted,
     * or provides an incorrect grid name or grid coordinates.
     * The caller passes a container
     * for recording the result of command processing.
     * 
     * @param command   the command containing the unattack instructions
     * @param result    
     *      container for recording the outcome of attempted execution
     */
    private void unattack( String command, Result result )
    {
        String[]    args        = split( command, result );
        int         argCount    = args.length;
        Grid2D      grid        = null;
        Label       labelCoords = null;
        
        if ( !result.getStatus() )
            ; // error message set by split
        else if ( argCount < 2 || argCount > 3 )
            result.addMessage( INVALID_ARG_COUNT, false );
        else if ( (grid = getGrid( args, result )) == null )
        {
            // error message already recorded by getGrid
        }
        else if ( (labelCoords = getLabelCoords( args )) == null )
            result.addMessage( INVALID_COORDINATES, false );
        else
        {
            UnattackCommand unattack    = 
                new UnattackCommand( grid, labelCoords );
            undoStack.executeCommand( unattack );
        }
    }

    /**
     * Validate and execute an {@code attack} command.
     * Including the command,
     * the client passes two or three arguments.
     * If there are three arguments
     * the second is taken as the name of the grid,
     * and the third as the coordinates to attack.
     * If there are two arguments,
     * the second is taken as the coordinates to attack,
     * and the grid is assumed to be the home grid.
     * The command can fail because
     * there are an incorrect number of arguments,
     * the target grid cannot be found,
     * the coordinates argument is malformed,
     * or the coordinates are out-of-bounds.
     * The result of command execution
     * is recorded in the given Result container.
     * 
     * @param command   the command arguments
     * @param isHit     true, if the attack hit an opponent's ship
     * @param result    the given result container
     */
    private void attack( String command, boolean isHit, Result result )
    {
        String[]    args        = split( command, result );
        int         argCount    = args.length;
        Grid2D      grid        = null;
        
        if ( !result.getStatus() )
            ; // error message set by split
        else if ( argCount < 2 || argCount > 3 )
            result.addMessage( INVALID_ARG_COUNT, false );
        else if ( (grid = getGrid( args, result )) == null )
        {
            // error message already recorded by getGrid
        }
        else
            attack( grid, args, isHit, result );
    }

    /**
     * Validate and execute a {@code strike} command.
     * Including the command,
     * the client passes two arguments,
     * the second being the coordinates
     * on the home grid to attack.
     * The command can fail because
     * there are an incorrect number of arguments,
     * the coordinates argument is malformed,
     * or the coordinates are out-of-bounds.
     * The result of command execution
     * is recorded in the given Result container.
     * 
     * @param command   the command arguments
     * @param result    the given result container
     */
    private void strike( String command, Result result )
    {
        String[]    args        = split( command, result );
        int         argCount    = args.length;
        Label       labelCoords;
        
        if ( !result.getStatus() )
            ; // error message set by split
        else if ( argCount != 2 )
            result.addMessage( INVALID_ARG_COUNT, false );
        else if ( (labelCoords = getLabelCoords( args )) == null )
            result.addMessage( INVALID_COORDINATES, false );
        else
        {
            StrikeCommand   cmd = new StrikeCommand( labelCoords );
            undoStack.executeCommand( cmd );
        }
    }

    /**
     * Validate and execute an {@code unstrike} command.
     * Including the command,
     * the client passes two arguments,
     * the second being the coordinates
     * on the home grid to unstrike.
     * The command can fail because
     * there are an incorrect number of arguments,
     * the coordinates argument is malformed,
     * or the coordinates are out-of-bounds.
     * The result of command execution
     * is recorded in the given Result container.
     * 
     * @param command   the command arguments
     * @param result    the given result container
     */
    private void unstrike( String command, Result result )
    {
        String[]    args        = split( command, result );
        int         argCount    = args.length;
        Label       labelCoords;
        
        if ( !result.getStatus() )
            ; // error message set by split
        else if ( argCount != 2 )
            result.addMessage( INVALID_ARG_COUNT, false );
        else if ( (labelCoords = getLabelCoords( args )) == null )
            result.addMessage( INVALID_COORDINATES, false );
        else
        {
            UnstrikeCommand   cmd = new UnstrikeCommand( labelCoords );
            undoStack.executeCommand( cmd );
        }
    }
    
    /**
     * This helper method is for the direct support of
     * {@link #attack(String, boolean, Result)}.
     * The argument list from the hit/miss command is passed in.
     * If there are two arguments,
     * the second is taken to be the grid coordinates,
     * otherwise the third is used.
     * If valid, 
     * an AttackCommand is generated and executed.
     * <p>
     * Precondition: 
     * The length of the args array has been validated.
     * 
     * @param grid      the grid to attack
     * @param args      the command arguments
     * @param isHit     
     *      true if this is a hit command, false for a miss command
     * @param result    container for recording the operation result
     */
    private void attack( 
        Grid2D grid, 
        String[] args, 
        boolean isHit, 
        Result result 
    )
    {
        Label   labelCoords = getLabelCoords( args );
        if ( labelCoords == null )
            result.addMessage( INVALID_COORDINATES, false );
        else
        {
            Command attack  = new AttackCommand( grid, labelCoords, isHit );
            undoStack.executeCommand( attack );
        }
    }
    
    /**
     * This helper method is for the direct support of
     * {@link #attack(String, boolean, Result)}.
     * The argument list from the attack command is passed in,
     * and, if there are more than two arguments,
     * the second is taken to be the name of the target grid.
     * The name of the target grid may be omitted 
     * if there is a single opponent.
     * If there are only two arguments,
     * and there is a single opponent,
     * the target grid is assumed to be the opponent's.
     * If found, the target grid is returned,
     * otherwise null is returned.
     * 
     * @param args      the argument list from the attack command
     * @param result    container for returning status of command execution
     * 
     * @return  the target grid, or null if not found
     */
    private static Grid2D getGrid( String[] args, Result result )
    {
        Grid2D  homeGrid    = Grid2D.getHomeGrid();
        Grid2D  grid        = null;
        if ( args.length > 2 )
        {
            grid = Grid2D.getGrid( args[1].trim() );
            if ( grid == homeGrid )
            {
                grid = null;
                result.addMessage( INVALID_GRID, false );
            }
            else if ( grid == null )
                result.addMessage( GRID_NOT_FOUND, false );
        }
        else
        {
            List<Grid2D>    allGrids    = Grid2D.getAllGrids();
            if ( allGrids.size() == 2 )
            {
                grid = allGrids.get( 0 );
                if ( grid == homeGrid )
                    grid = allGrids.get( 1 );
            }
            else
                result.addMessage( GRID_NOT_FOUND, false );
        }
        return grid;
    }
    
    /**
     * This helper method is for the direct support of
     * {@link #attack(String, boolean, Result)} and
     * {@link #strike(String, Result)}.
     * The argument list from the attack/strike command is passed in.
     * If there are two arguments,
     * the second is taken to be the grid coordinates,
     * otherwise the third is used.
     * If valid, 
     * the given argument is converted to a GridCoords object
     * and returned,
     * otherwise null is returned.
     * 
     * @param args      the argument list from the attack command
     * 
     * @return  the converted GridCoords object, or null if not found
     */
    private static Label getLabelCoords( String[] args )
    {
        Grid2D      homeGrid    = Grid2D.getHomeGrid();
        String      labelArg    = args.length > 2 ? args[2] : args[1];
        Label       labelCoords = new Label( labelArg.trim() );
        if ( !labelCoords.isStatus() )
            labelCoords = null;
        // TODO Grid2D.contains should be static
        else if ( !homeGrid.contains( labelCoords.getGridCoords() ) )
            labelCoords = null;
        
        return labelCoords;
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
     * "No-operation,"
     * a method that does nothing,
     * but can be convenient for use in lambdas.
     */
    private void noop()
    {
    }
    
    /**
     * Defines the actions to take when attacking a cell,
     * or undoing a previously executed attack.
     */
    private static class AttackCommand implements Command
    {
        /** The target grid. */
        private final Grid2D        grid;
        /** The target coordinates. */
        private final GridCoords    gridCoords;
        /** True, if the target coordinates are occupied. */
        private final boolean       isHit;
        
        /** The original is-attacked state. */
        private boolean isSplattedOrig;
        /** The original is-occupied state. */
        private boolean isOpponentOrig;
        
        /**
         * Constructor.
         * Fully initializes an object of this type.
         * 
         * @param grid          the grid being attacked
         * @param labelCoords   the coordinates being attacked
         * @param isHit         true if the target coordinates are occupied
         */
        public AttackCommand( Grid2D grid, Label labelCoords, boolean isHit )
        {
            super();
            this.grid = grid;
            this.gridCoords = labelCoords.getGridCoords();
            this.isHit = isHit;
        }

        @Override
        public void execute()
        {
            Cell2DView  cell    = grid.getCellView( gridCoords );
            isSplattedOrig = cell.isSplatted();
            isOpponentOrig = cell.isOpponent();
            grid.attack( gridCoords );
            grid.setOpponent( gridCoords, isHit );
        }

        @Override
        public void undo()
        {
            if ( isSplattedOrig )
                grid.attack( gridCoords );
            else
                grid.unattack( gridCoords );
            grid.setOpponent( gridCoords, isOpponentOrig );
        }        
    }
    
    /**
     * Encapsulates undo/redo logic for the strike command.
     */
    private static class StrikeCommand implements Command
    {
        /** The target coordinates on the home grid. */
        private final GridCoords    gridCoords;
        /** The original is-attacked state. */
        private boolean             isSplattedOrig;
        
        /**
         * Constructor.
         * 
         * @param labelCoords   the target coordinates
         */
        public StrikeCommand( Label labelCoords )
        {
            gridCoords = labelCoords.getGridCoords();
        }
        
        @Override
        public void execute()
        {
            Grid2D      home    = Grid2D.getHomeGrid();
            Cell2DView  cell    = home.getCellView( gridCoords );
            isSplattedOrig = cell.isSplatted();
            home.attack( gridCoords );
        }
        
        @Override
        public void undo()
        {
            Grid2D      home    = Grid2D.getHomeGrid();
            if ( !isSplattedOrig )
                home.unattack( gridCoords );
        }
    }
    
    /**
     * Encapsulates undo/redo logic for the unstrike command.
     * Note that the unstrike command, itself, 
     * is intended to reverse a previously executed strike command.
     */
    private static class UnstrikeCommand implements Command
    {
        /** Target coordinates on the home grid. */
        private final GridCoords    gridCoords;
        /** Is-attacked state prior to command execution. */
        private boolean             isSplattedOrig;
        
        /**
         * Constructor.
         * 
         * @param labelCoords   target of the unstrike command
         */
        public UnstrikeCommand( Label labelCoords )
        {
            gridCoords = labelCoords.getGridCoords();
        }
        
        @Override
        public void execute()
        {
            Grid2D      home    = Grid2D.getHomeGrid();
            Cell2DView  cell    = home.getCellView( gridCoords );
            isSplattedOrig = cell.isSplatted();
            home.unattack( gridCoords );
        }
        
        @Override
        public void undo()
        {
            Grid2D      home    = Grid2D.getHomeGrid();
            if ( isSplattedOrig )
                home.attack( gridCoords );
        }
    }

    /**
     * Defines the actions to take when unattacking a cell,
     * or undoing a previously executed unattack.
     * Note that unattack itself is intended
     * to reverse a prior hit or miss command.
     */
    private static class UnattackCommand implements Command
    {
        /** The target grid. */
        private final Grid2D        grid;
        /** The target coordinates. */
        private final GridCoords    gridCoords;
        
        /** The original is-attacked state. */
        private boolean isSplattedOrig;
        /** The original is-occupied state. */
        private boolean isOpponentOrig;
        
        /**
         * Constructor.
         * Fully initializes an object of this type.
         * 
         * @param grid          the grid being unattacked
         * @param labelCoords   the coordinates being unattacked
         */
        public UnattackCommand( Grid2D grid, Label labelCoords )
        {
            super();
            this.grid = grid;
            this.gridCoords = labelCoords.getGridCoords();
        }

        @Override
        public void execute()
        {
            Cell2DView  cell    = grid.getCellView( gridCoords );
            isSplattedOrig = cell.isSplatted();
            isOpponentOrig = cell.isOpponent();
            grid.unattack( gridCoords );
            grid.setOpponent( gridCoords, false );
        }

        @Override
        public void undo()
        {
            if ( isSplattedOrig )
                grid.attack( gridCoords );
            else
                grid.unattack( gridCoords );
            grid.setOpponent( gridCoords, isOpponentOrig );
        }
    }
}
