
const vscode = require("vscode");

// runs your file when you hit the little play button. thats it thats the extension
function activate(context) {
    const runCommand = vscode.commands.registerCommand("epp.runFile", async () => {
        const editor = vscode.window.activeTextEditor;

        if (!editor) {
            vscode.window.showErrorMessage("No EPP file is currently open.");
            return;
        }

        const document = editor.document;

        if (document.languageId !== "epp") {
            vscode.window.showErrorMessage("Please open an English++ file.");
            return;
        }

        if (document.isDirty) {
            const saved = await document.save();

            if (!saved) {
                vscode.window.showErrorMessage("Save the file before running it.");
                return;
            }
        }

        const file = document.uri.fsPath;
        const terminal = vscode.window.createTerminal("English++");

        terminal.show();
        terminal.sendText(
            `"C:\\EnglishPlusPlus\\English.bat" "${file}"`
        );
    });

    context.subscriptions.push(runCommand);
}

function deactivate() {}

module.exports = {
    activate,
    deactivate
};
