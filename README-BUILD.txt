BUILDING UPRISINGCORE WITH GITHUB ACTIONS

1. Create a GitHub repository (for example: UprisingCore).
2. Upload the CONTENTS of this folder to the repository's main branch.
   The pom.xml must be at the repository root, and the .github folder must
   also be at the repository root.
3. Open the repository on GitHub and select the Actions tab.
4. If GitHub asks, enable Actions for the repository.
5. The workflow named "Build UprisingCore" should run after the push.
   You can also start it manually using Actions > Build UprisingCore > Run workflow.
6. When the run finishes successfully, open that run and find Artifacts.
   Download UprisingCore-1.0.0. The downloaded artifact is a ZIP containing
   the compiled plugin JAR.
7. Extract that ZIP and place UprisingCore-1.0.0.jar in your server's plugins folder.

IMPORTANT:
- This workflow compiles with Java 21 and the Maven configuration in pom.xml.
- The project currently declares Paper API 1.20.4 and VaultAPI/PlaceholderAPI
  as provided dependencies. Install any required dependencies on your server.
- A successful build confirms compilation, not that every feature works on
  your exact server version. Test on a backup/test server first.
