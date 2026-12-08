using System;
using System.Diagnostics;
using System.IO;
using System.Windows.Forms;

class Launcher
{
    static void Main()
    {
        string dir = Path.GetDirectoryName(System.Reflection.Assembly.GetExecutingAssembly().Location);
        string name = Path.GetFileNameWithoutExtension(System.Reflection.Assembly.GetExecutingAssembly().Location);
        string jar = Path.Combine(dir, name + ".jar");

        string java = null;

        string jh = Environment.GetEnvironmentVariable("JAVA_HOME");
        if (jh != null)
        {
            string c = Path.Combine(jh, "bin", "javaw.exe");
            if (File.Exists(c)) java = c;
        }

        if (java == null)
        {
            string path = Environment.GetEnvironmentVariable("PATH") ?? "";
            foreach (string p in path.Split(';'))
            {
                string t = Path.Combine(p.Trim(), "javaw.exe");
                if (File.Exists(t)) { java = t; break; }
            }
        }

        if (java == null) java = "javaw.exe";

        if (!File.Exists(jar))
        {
            MessageBox.Show("Application file not found:\n" + jar, name, MessageBoxButtons.OK, MessageBoxIcon.Error);
            return;
        }

        try
        {
            Process.Start(new ProcessStartInfo
            {
                FileName = java,
                Arguments = "-Dfile.encoding=UTF-8 -Xmx512m -jar \"" + jar + "\"",
                WorkingDirectory = dir,
                UseShellExecute = true
            });
        }
        catch (Exception ex)
        {
            MessageBox.Show("Failed to start application:\n" + ex.Message, name, MessageBoxButtons.OK, MessageBoxIcon.Error);
        }
    }
}
