package com.liskovsoft.youtubeapi.lounge.models.commands;

import com.liskovsoft.googlecommon.common.converters.jsonpath.JsonPath;

import java.util.List;

/** Maps a Lounge event batch to commands and their payloads. */
public class CommandList {
    @JsonPath("$[*]")
    private List<CommandItem> mCommands;

    public List<CommandItem> getCommands() {
        return mCommands;
    }

    public String getParam(String commandName) {
        if (mCommands == null) {
            return null;
        }

        for (CommandItem command : mCommands) {
            if (command != null && commandName.equals(command.getType())) {
                List<?> params = command.getParams();
                if (params == null || params.isEmpty() || !(params.get(0) instanceof String)) return null;
                String value = (String) params.get(0);
                return value.isEmpty() ? null : value;
            }
        }

        return null;
    }
}
